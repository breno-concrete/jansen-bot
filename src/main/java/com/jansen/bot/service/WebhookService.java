package com.jansen.bot.service;

import com.jansen.bot.client.EvolutionClient;
import com.jansen.bot.model.ClaudeAction;
import com.jansen.bot.model.EvolutionWebhookPayload;
import com.jansen.bot.rehearsal.adapters.in.ComandoInterpretado;
import com.jansen.bot.rehearsal.adapters.in.InterpretadorDeComando;
import com.jansen.bot.rehearsal.adapters.in.InterpretadorDeVoto;
import com.jansen.bot.rehearsal.adapters.in.VotoInterpretado;
import com.jansen.bot.rehearsal.application.RehearsalLifecycleService;
import com.jansen.bot.rehearsal.application.RehearsalVotingService;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Orquestra o fluxo completo: webhook → Gemini → ação → resposta WhatsApp.
 */
@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final GeminiService geminiService;
    private final ActionDispatcher actionDispatcher;
    private final EvolutionClient evolutionClient;
    private final InterpretadorDeVoto interpretadorDeVoto;
    private final InterpretadorDeComando interpretadorDeComando;
    private final RehearsalVotingService votacao;
    private final RehearsalLifecycleService ciclo;
    private final RehearsalRepositoryPort ensaios;

    public WebhookService(
            GeminiService geminiService,
            ActionDispatcher actionDispatcher,
            EvolutionClient evolutionClient,
            InterpretadorDeVoto interpretadorDeVoto,
            InterpretadorDeComando interpretadorDeComando,
            RehearsalVotingService votacao,
            RehearsalLifecycleService ciclo,
            RehearsalRepositoryPort ensaios) {
        this.geminiService = geminiService;
        this.actionDispatcher = actionDispatcher;
        this.evolutionClient = evolutionClient;
        this.interpretadorDeVoto = interpretadorDeVoto;
        this.interpretadorDeComando = interpretadorDeComando;
        this.votacao = votacao;
        this.ciclo = ciclo;
        this.ensaios = ensaios;
    }

    /**
     * Processa payload do webhook da Evolution API.
     */
    public void processWebhook(EvolutionWebhookPayload payload) {
        if (!payload.isIncomingMessage()) {
            log.debug("Ignorando evento: {}", payload.event());
            return;
        }

        String phone = payload.extractSenderPhone();
        String message = payload.extractMessageText();
        String senderName = payload.extractSenderName();

        log.info("Mensagem recebida de {} ({}): {}", senderName, phone, message);

        // 0. Atalho sem IA (T024, P-031): com ensaio aberto, "sim"/"não" (+ tipo) é voto direto.
        // O serviço já responde ao integrante (FR-005) ou o ignora em silêncio (FR-020).
        // O "não" pode trazer o motivo na mesma mensagem (FR-006).
        boolean haVotacaoAberta = !ensaios.buscarComVotacaoAberta().isEmpty();
        Optional<VotoInterpretado> voto = haVotacaoAberta ? interpretadorDeVoto.interpretar(message) : Optional.empty();
        if (voto.isPresent()) {
            log.info("Voto reconhecido sem IA: {} para a mensagem '{}'", voto.get(), message);
            votacao.registrarVoto(
                    phone, voto.get().escolha(), voto.get().tipo(), voto.get().motivo());
            return;
        }

        // 0b. "cheguei" sem IA (FR-012, research D14), com ou sem votação aberta: vem antes do motivo,
        // porque um "cheguei" nunca é motivo (FR-009). O "acabou" ganha atalho na US5.
        Optional<ComandoInterpretado> comando = interpretadorDeComando.interpretar(message);
        if (comando.isPresent() && comando.get().comando() == ComandoInterpretado.Comando.CHEGUEI) {
            log.info("Chegada reconhecida sem IA para a mensagem '{}'", message);
            enviarSeHouver(phone, ciclo.registrarChegada(phone, comando.get().tipo()));
            return;
        }

        // 0c. Motivo pendente (FR-009, research D9): só com votação aberta, e depois do voto,
        // que tem prioridade.
        if (haVotacaoAberta && votacao.registrarMotivo(phone, message)) {
            log.info("Mensagem de {} registrada como motivo do não", phone);
            return;
        }

        // 1. Envia para Gemini interpretar
        ClaudeAction action = geminiService.interpret(phone, message);

        // 2. Executa a ação e obtém resposta
        String response = actionDispatcher.dispatch(phone, action);

        // 3. Usa resposta da Gemini se o dispatcher não gerou uma específica (null).
        // Texto vazio = "não envie nada": o serviço de votação já respondeu (T024).
        if (response == null) {
            response = action.resposta();
        }

        // 4. Envia resposta via Evolution API
        enviarSeHouver(phone, response);
    }

    private void enviarSeHouver(String phone, String resposta) {
        if (resposta != null && !resposta.isBlank()) {
            evolutionClient.sendTextMessage(phone, resposta);
        }
    }
}
