package com.jansen.bot.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jansen.bot.config.AppProperties;
import com.jansen.bot.model.ClaudeAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.util.retry.Retry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Cliente para a Groq API (OpenAI-compatible format).
 * Envia mensagem do usuário + contexto e recebe JSON estruturado.
 * Se o modelo responder texto solto em vez de JSON, o texto vira um RESPONDER.
 */
@Component
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private final WebClient geminiWebClient;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final String systemPromptTemplate;

    public GeminiClient(@org.springframework.beans.factory.annotation.Qualifier("geminiWebClient") WebClient geminiWebClient,
                        AppProperties properties, ObjectMapper objectMapper) throws IOException {
        this.geminiWebClient = geminiWebClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.systemPromptTemplate = loadSystemPrompt();
    }

    /**
     * Processa mensagem do membro e retorna ação estruturada.
     */
    public ClaudeAction processMessage(String userMessage, String contextJson) {
        String systemPrompt = systemPromptTemplate.replace("{{CONTEXTO}}", contextJson);

        // Formato OpenAI (Groq-compatible). response_format liga o modo JSON do Groq.
        Map<String, Object> requestBody = Map.of(
                "model", properties.getGeminiModel(),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userMessage)
                ),
                "max_tokens", properties.getGeminiMaxTokens(),
                "temperature", 0.3,
                "response_format", Map.of("type", "json_object")
        );

        try {
            String response = geminiWebClient.post()
                    .uri("/v1/chat/completions")
                    .header("Authorization", "Bearer " + properties.getGeminiApiKey())
                    .bodyValue(requestBody)
                    .retrieve()
                    .onStatus(status -> status.isError(), resp ->
                            resp.bodyToMono(String.class)
                                    .map(body -> toException(resp.statusCode().value(), body))
                    )
                    .bodyToMono(String.class)
                    // Texto fora do JSON já é a resposta: não adianta tentar de novo.
                    .retryWhen(Retry.fixedDelay(2, Duration.ofSeconds(2))
                            .filter(e -> !(e instanceof TextoForaDoJsonException)))
                    .block(Duration.ofSeconds(30));

            return parseResponse(response);
        } catch (TextoForaDoJsonException e) {
            return responderComTexto(e.texto);
        } catch (Exception e) {
            log.error("Erro na Groq API: {}", e.getMessage());
            return new ClaudeAction(
                    "RESPONDER",
                    "Eita, deu um bug aqui 😅 Tenta de novo daqui a pouco!",
                    null
            );
        }
    }

    private RuntimeException toException(int status, String body) {
        String texto = textoForaDoJson(body);
        if (texto != null) {
            return new TextoForaDoJsonException(texto);
        }
        log.error("Groq API HTTP {}: {}", status, body);
        return new RuntimeException("Groq HTTP " + status + ": " + body);
    }

    /**
     * No modo JSON, se o modelo escreve texto solto, o Groq devolve HTTP 400 com
     * code "json_validate_failed" e o texto em "failed_generation".
     * Retorna esse texto se ele puder ir pro usuário; senão, null.
     */
    private String textoForaDoJson(String body) {
        try {
            JsonNode error = objectMapper.readTree(body).path("error");
            if (!"json_validate_failed".equals(error.path("code").asText())) {
                return null;
            }
            String texto = error.path("failed_generation").asText("").trim();
            return pareceTextoParaUsuario(texto) ? texto : null;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private ClaudeAction responderComTexto(String texto) {
        log.warn("Modelo respondeu fora do JSON; usando o texto como RESPONDER: {}", texto);
        return new ClaudeAction("RESPONDER", texto, null);
    }

    /** Texto vazio ou JSON quebrado (começa com { ou [) não vai pro usuário. */
    private static boolean pareceTextoParaUsuario(String texto) {
        return !texto.isBlank() && !texto.startsWith("{") && !texto.startsWith("[");
    }

    /** Erro do Groq que traz o texto que o modelo escreveu fora do JSON. */
    private static final class TextoForaDoJsonException extends RuntimeException {
        private final String texto;

        TextoForaDoJsonException(String texto) {
            super("Modelo respondeu fora do JSON");
            this.texto = texto;
        }
    }

    private ClaudeAction parseResponse(String response) throws IOException {
        JsonNode root = objectMapper.readTree(response);

        // OpenAI format: choices[0].message.content
        String text = root.path("choices")
                .path(0)
                .path("message")
                .path("content")
                .asText("");

        // Remove markdown se presente
        text = text.trim();
        if (text.startsWith("```")) {
            text = text.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
        }

        try {
            return objectMapper.readValue(text, ClaudeAction.class);
        } catch (JsonProcessingException e) {
            if (!pareceTextoParaUsuario(text)) {
                throw e;
            }
            return responderComTexto(text);
        }
    }

    private String loadSystemPrompt() throws IOException {
        ClassPathResource resource = new ClassPathResource("system-prompt.txt");
        return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
