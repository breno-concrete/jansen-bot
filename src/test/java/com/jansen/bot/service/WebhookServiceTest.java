package com.jansen.bot.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jansen.bot.client.EvolutionClient;
import com.jansen.bot.model.ClaudeAction;
import com.jansen.bot.model.EvolutionWebhookPayload;
import com.jansen.bot.rehearsal.adapters.in.InterpretadorDeComando;
import com.jansen.bot.rehearsal.adapters.in.InterpretadorDeVoto;
import com.jansen.bot.rehearsal.application.RehearsalLifecycleService;
import com.jansen.bot.rehearsal.application.RehearsalVotingService;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.domain.Voto;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** T024: o atalho "sim/não" sem IA passa a usar o InterpretadorDeVoto e os ensaios do Postgres (FR-004, FR-022). */
@ExtendWith(MockitoExtension.class)
class WebhookServiceTest {

    private static final String MEMBRO = "5511999991111";

    @Mock
    private GeminiService geminiService;

    @Mock
    private ActionDispatcher actionDispatcher;

    @Mock
    private EvolutionClient evolutionClient;

    @Mock
    private RehearsalVotingService votacao;

    @Mock
    private RehearsalLifecycleService ciclo;

    @Mock
    private RehearsalRepositoryPort ensaios;

    private WebhookService webhook;

    @BeforeEach
    void setUp() {
        webhook = new WebhookService(
                geminiService,
                actionDispatcher,
                evolutionClient,
                new InterpretadorDeVoto(),
                new InterpretadorDeComando(),
                votacao,
                ciclo,
                ensaios);
    }

    @Test
    @DisplayName(
            "FR-022/T024: com ensaio aberto, 'sim, vocal' é voto: vai direto ao serviço, sem IA e sem resposta duplicada")
    void votoComEnsaioAberto_vaiDiretoAoServico() throws Exception {
        ensaioAberto();

        webhook.processWebhook(mensagem("sim, vocal"));

        verify(votacao).registrarVoto(MEMBRO, Voto.Escolha.SIM, TipoEnsaio.VOCAL, null);
        verifyNoInteractions(geminiService, actionDispatcher);
        verify(evolutionClient, never()).sendTextMessage(anyString(), anyString());
    }

    @Test
    @DisplayName("P-031/T024: sem ensaio aberto, um 'sim' solto vai para a IA")
    void semEnsaioAberto_simVaiParaAIA() throws Exception {
        ClaudeAction acao = new ClaudeAction("RESPONDER", "oi", null);
        when(geminiService.interpret(MEMBRO, "sim")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("oi");

        webhook.processWebhook(mensagem("sim"));

        verifyNoInteractions(votacao);
        verify(evolutionClient).sendTextMessage(MEMBRO, "oi");
    }

    @Test
    @DisplayName("P-031/T024: com ensaio aberto, texto que não é inteiramente um voto vai para a IA")
    void ensaioAberto_textoLivreVaiParaAIA() throws Exception {
        ensaioAberto();
        ClaudeAction acao = new ClaudeAction("RESPONDER", "dia 25", null);
        when(geminiService.interpret(MEMBRO, "quando é o ensaio?")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("dia 25");

        webhook.processWebhook(mensagem("quando é o ensaio?"));

        // não vira voto; com votação aberta o webhook só pergunta se há motivo pendente (FR-009)
        verify(votacao).registrarMotivo(MEMBRO, "quando é o ensaio?");
        verifyNoMoreInteractions(votacao);
        verify(evolutionClient).sendTextMessage(MEMBRO, "dia 25");
    }

    @Test
    @DisplayName("T024: dispatcher devolvendo texto vazio significa 'não enviar nada' (o serviço já respondeu)")
    void respostaVazia_naoEnviaNada() throws Exception {
        ClaudeAction acao = new ClaudeAction("CONFIRMAR_PRESENCA", "ok da IA", null);
        when(geminiService.interpret(MEMBRO, "vou nesse")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("");

        webhook.processWebhook(mensagem("vou nesse"));

        verify(evolutionClient, never()).sendTextMessage(anyString(), anyString());
    }

    @Test
    @DisplayName("T029/FR-009: com ensaio aberto, a mensagem que vira motivo não chega à IA e nada é enviado")
    void ensaioAberto_motivoRegistrado_naoVaiParaAIA() throws Exception {
        ensaioAberto();
        when(votacao.registrarMotivo(MEMBRO, "vou viajar")).thenReturn(true);

        webhook.processWebhook(mensagem("vou viajar"));

        verifyNoInteractions(geminiService);
        verify(evolutionClient, never()).sendTextMessage(anyString(), anyString());
    }

    @Test
    @DisplayName("T029/FR-009: com ensaio aberto, se não há motivo aguardando (false), a mensagem vai para a IA")
    void ensaioAberto_semMotivoAguardando_vaiParaAIA() throws Exception {
        ensaioAberto();
        when(votacao.registrarMotivo(MEMBRO, "oi pessoal")).thenReturn(false);
        ClaudeAction acao = new ClaudeAction("RESPONDER", "olá", null);
        when(geminiService.interpret(MEMBRO, "oi pessoal")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("olá");

        webhook.processWebhook(mensagem("oi pessoal"));

        verify(evolutionClient).sendTextMessage(MEMBRO, "olá");
    }

    @Test
    @DisplayName("T029/FR-007: 'não, vou trabalhar' é voto com motivo e nunca passa por registrarMotivo")
    void votoComMotivo_vaiParaRegistrarVoto() throws Exception {
        ensaioAberto();

        webhook.processWebhook(mensagem("não, vou trabalhar"));

        verify(votacao).registrarVoto(MEMBRO, Voto.Escolha.NAO, null, "vou trabalhar");
        verify(votacao, never()).registrarMotivo(anyString(), anyString());
        verifyNoInteractions(geminiService, actionDispatcher);
        verify(evolutionClient, never()).sendTextMessage(anyString(), anyString());
    }

    @Test
    @DisplayName("T029/FR-009: sem ensaio aberto, registrarMotivo nem é chamado")
    void semEnsaioAberto_naoTentaRegistrarMotivo() throws Exception {
        ClaudeAction acao = new ClaudeAction("RESPONDER", "oi", null);
        when(geminiService.interpret(MEMBRO, "vou viajar")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("oi");

        webhook.processWebhook(mensagem("vou viajar"));

        verify(votacao, never()).registrarMotivo(anyString(), anyString());
    }

    @Test
    @DisplayName(
            "T040/FR-012: sem votação aberta, 'cheguei, tô estacionando' vai ao serviço (tipo null) e a resposta é enviada")
    void cheguei_semVotacaoAberta_vaiAoServicoDeCiclo() throws Exception {
        when(ciclo.registrarChegada(MEMBRO, null)).thenReturn("Chegada registrada às 19:05 no ensaio vocal.");

        webhook.processWebhook(mensagem("cheguei, tô estacionando"));

        verify(ciclo).registrarChegada(MEMBRO, null);
        verify(evolutionClient).sendTextMessage(MEMBRO, "Chegada registrada às 19:05 no ensaio vocal.");
        verifyNoInteractions(geminiService, actionDispatcher, votacao);
    }

    @Test
    @DisplayName("T040/FR-012: 'cheguei vocal' passa o tipo VOCAL ao serviço")
    void chegueiComTipo_passaOTipo() throws Exception {
        when(ciclo.registrarChegada(MEMBRO, TipoEnsaio.VOCAL))
                .thenReturn("Chegada registrada às 19:05 no ensaio vocal.");

        webhook.processWebhook(mensagem("cheguei vocal"));

        verify(ciclo).registrarChegada(MEMBRO, TipoEnsaio.VOCAL);
        verify(evolutionClient).sendTextMessage(MEMBRO, "Chegada registrada às 19:05 no ensaio vocal.");
        verifyNoInteractions(geminiService, actionDispatcher);
    }

    @Test
    @DisplayName("T040/FR-012: com votação aberta, 'cheguei' não vira motivo do não e não vai para a IA")
    void chegueiComVotacaoAberta_naoViraMotivoNemVaiParaAIA() throws Exception {
        lenient()
                .when(ensaios.buscarComVotacaoAberta())
                .thenReturn(List.of(Ensaio.criar(
                        TipoEnsaio.VOCAL, "25/10/2026 19:00", "Estúdio X", Instant.parse("2026-10-10T10:00:00Z"))));
        when(ciclo.registrarChegada(MEMBRO, null))
                .thenReturn("Só quem confirmou presença registra chegada. Sua chegada não foi registrada.");

        webhook.processWebhook(mensagem("cheguei"));

        verify(ciclo).registrarChegada(MEMBRO, null);
        verify(votacao, never()).registrarMotivo(anyString(), anyString());
        verify(votacao, never()).registrarVoto(anyString(), any(), any(), any());
        verifyNoInteractions(geminiService, actionDispatcher);
        verify(evolutionClient)
                .sendTextMessage(
                        MEMBRO, "Só quem confirmou presença registra chegada. Sua chegada não foi registrada.");
    }

    @Test
    @DisplayName("T040/FR-012: resposta vazia do serviço (não é integrante) não envia nada")
    void chegueiComRespostaVazia_naoEnviaNada() throws Exception {
        when(ciclo.registrarChegada(MEMBRO, null)).thenReturn("");

        webhook.processWebhook(mensagem("cheguei"));

        verify(ciclo).registrarChegada(MEMBRO, null);
        verify(evolutionClient, never()).sendTextMessage(anyString(), anyString());
        verifyNoInteractions(geminiService, actionDispatcher);
    }

    @Test
    @DisplayName("T040: 'cheguei?' é pergunta, não comando: vai para a IA e não chega ao serviço de ciclo")
    void chegueiComInterrogacao_vaiParaAIA() throws Exception {
        ClaudeAction acao = new ClaudeAction("RESPONDER", "ninguém chegou ainda", null);
        when(geminiService.interpret(MEMBRO, "cheguei?")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("ninguém chegou ainda");

        webhook.processWebhook(mensagem("cheguei?"));

        verifyNoInteractions(ciclo);
        verify(evolutionClient).sendTextMessage(MEMBRO, "ninguém chegou ainda");
    }

    @Test
    @DisplayName("T040: 'acabou' ainda não tem atalho (fase 6): segue para a IA e não chega ao serviço de ciclo")
    void acabou_aindaVaiParaAIA() throws Exception {
        ClaudeAction acao = new ClaudeAction("RESPONDER", "ok", null);
        when(geminiService.interpret(MEMBRO, "acabou")).thenReturn(acao);
        when(actionDispatcher.dispatch(MEMBRO, acao)).thenReturn("ok");

        webhook.processWebhook(mensagem("acabou"));

        verifyNoInteractions(ciclo);
        verify(evolutionClient).sendTextMessage(MEMBRO, "ok");
    }

    private void ensaioAberto() {
        when(ensaios.buscarComVotacaoAberta())
                .thenReturn(List.of(Ensaio.criar(
                        TipoEnsaio.VOCAL, "25/10/2026 19:00", "Estúdio X", Instant.parse("2026-10-10T10:00:00Z"))));
    }

    private EvolutionWebhookPayload mensagem(String texto) throws Exception {
        String json = "{\"event\":\"messages.upsert\",\"data\":{\"key\":{\"remoteJid\":\"" + MEMBRO
                + "@s.whatsapp.net\",\"fromMe\":false},\"message\":{\"conversation\":\"" + texto + "\"}}}";
        return new ObjectMapper().readValue(json, EvolutionWebhookPayload.class);
    }
}
