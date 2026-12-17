package com.jansen.bot.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jansen.bot.config.AppProperties;
import com.jansen.bot.model.ClaudeAction;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Testa o GeminiClient contra um "Groq falso": um servidor HTTP local
 * (o HttpServer que já vem no JDK) que devolve a resposta que cada teste escolher.
 *
 * Caso real (18/11): o modelo respondeu "Fui criado..." em texto solto, o parse de JSON
 * quebrou e o usuário recebeu "deu um bug".
 */
class GeminiClientTest {

    private static final String MENSAGEM_DE_ERRO = "Eita, deu um bug aqui 😅 Tenta de novo daqui a pouco!";

    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicInteger chamadasRecebidas = new AtomicInteger();

    private HttpServer groqFalso;
    private volatile int statusDaResposta;
    private volatile String corpoDaResposta;
    private volatile String corpoRecebido;

    private GeminiClient client;

    @BeforeEach
    void setUp() throws IOException {
        groqFalso = HttpServer.create(new InetSocketAddress(0), 0); // porta 0 = qualquer porta livre
        groqFalso.createContext("/v1/chat/completions", exchange -> {
            chamadasRecebidas.incrementAndGet();
            corpoRecebido = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            byte[] bytes = corpoDaResposta.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusDaResposta, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        groqFalso.start();

        AppProperties properties = mock(AppProperties.class);
        when(properties.getGeminiModel()).thenReturn("modelo-de-teste");
        when(properties.getGeminiMaxTokens()).thenReturn(300);
        when(properties.getGeminiApiKey()).thenReturn("chave-de-teste");

        WebClient webClient = WebClient.builder()
                .baseUrl("http://localhost:" + groqFalso.getAddress().getPort())
                .build();

        client = new GeminiClient(webClient, properties, mapper);
    }

    @AfterEach
    void tearDown() {
        groqFalso.stop(0);
    }

    @Test
    @DisplayName("pede ao Groq o modo JSON (response_format = json_object)")
    void request_pedeModoJson() throws Exception {
        groqResponde200("{\"acao\":\"RESPONDER\",\"resposta\":\"oi\"}");

        client.processMessage("oi", "{}");

        JsonNode corpo = mapper.readTree(corpoRecebido);
        assertEquals("json_object", corpo.path("response_format").path("type").asText());
    }

    @Test
    @DisplayName("resposta em JSON continua virando a ação normalmente")
    void respostaEmJson_viraAcao() throws Exception {
        groqResponde200("{\"acao\":\"CONFIRMAR_PRESENCA\",\"resposta\":\"Anotado!\"}");

        ClaudeAction acao = client.processMessage("vou no ensaio", "{}");

        assertEquals("CONFIRMAR_PRESENCA", acao.acao());
        assertEquals("Anotado!", acao.resposta());
    }

    @Test
    @DisplayName("HTTP 200 com texto solto: o texto vira RESPONDER em vez da mensagem de bug")
    void respostaEmTextoSolto_viraResponder() throws Exception {
        groqResponde200("Fui criado pelo Breno.");

        ClaudeAction acao = client.processMessage("Quem te criou?", "{}");

        assertEquals("RESPONDER", acao.acao());
        assertEquals("Fui criado pelo Breno.", acao.resposta());
    }

    @Test
    @DisplayName("HTTP 400 json_validate_failed: usa o failed_generation como RESPONDER, sem retry")
    void groqRecusaJson_usaFailedGeneration_semRetry() throws Exception {
        groqRecusaJson("Fui criado pelo Breno.");

        ClaudeAction acao = client.processMessage("Quem te criou?", "{}");

        assertEquals("RESPONDER", acao.acao());
        assertEquals("Fui criado pelo Breno.", acao.resposta());
        assertEquals(1, chamadasRecebidas.get(), "não deve tentar de novo: o texto já é a resposta");
    }

    @Test
    @DisplayName("JSON quebrado não vai pro usuário: cai na mensagem de bug")
    void jsonQuebrado_naoVaiProUsuario() throws Exception {
        groqResponde200("{\"acao\":\"RESPONDER\",\"resposta\":");

        ClaudeAction acao = client.processMessage("oi", "{}");

        assertEquals("RESPONDER", acao.acao());
        assertEquals(MENSAGEM_DE_ERRO, acao.resposta());
    }

    /** Resposta 200 do Groq (formato OpenAI) com o texto que o modelo "escreveu". */
    private void groqResponde200(String conteudoDoModelo) throws Exception {
        statusDaResposta = 200;
        corpoDaResposta = mapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of(
                        "message", Map.of("role", "assistant", "content", conteudoDoModelo)))));
    }

    /** Erro 400 que o Groq devolve quando, no modo JSON, o modelo escreve fora do JSON. */
    private void groqRecusaJson(String failedGeneration) throws Exception {
        statusDaResposta = 400;
        corpoDaResposta = mapper.writeValueAsString(Map.of(
                "error", Map.of(
                        "message", "Failed to generate JSON. Please adjust your prompt. See 'failed_generation' for more details.",
                        "type", "invalid_request_error",
                        "code", "json_validate_failed",
                        "failed_generation", failedGeneration)));
    }
}
