package com.jansen.bot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jansen.bot.client.EvolutionClient;
import com.jansen.bot.config.AppProperties;
import com.jansen.bot.exception.EnsaioDoMesmoTipoAbertoException;
import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.model.ClaudeAction;
import com.jansen.bot.rehearsal.application.RehearsalLifecycleService;
import com.jansen.bot.rehearsal.application.RehearsalVotingService;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.repository.GoogleSheetsRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** T018: CONFIRMAR_ENSAIO e CANCELAR_ENSAIO passam pelo RehearsalLifecycleService; FR-027 no AGENDAR_ENSAIO. */
@ExtendWith(MockitoExtension.class)
class ActionDispatcherDecisaoEnsaioTest {

    private static final String LIDER = "5511999990000";

    @Mock
    private RehearsalVotingService votacao;

    @Mock
    private RehearsalService rehearsalService;

    @Mock
    private BroadcastService broadcastService;

    @Mock
    private GoogleSheetsRepository repository;

    @Mock
    private EvolutionClient evolutionClient;

    @Mock
    private AppProperties properties;

    @Mock
    private ShowService showService;

    @Mock
    private ArrivalService arrivalService;

    @Mock
    private MemberOfMonthService memberOfMonthService;

    @Mock
    private MusicSuggestionService musicSuggestionService;

    @Mock
    private RehearsalCounterService rehearsalCounterService;

    @Mock
    private RehearsalLifecycleService ciclo;

    @InjectMocks
    private ActionDispatcher dispatcher;

    @Test
    @DisplayName("FR-005/T018: CONFIRMAR_ENSAIO com tipo chama o serviço com vaiTer=true e devolve a resposta dele")
    void confirmar_comTipo() {
        when(ciclo.decidir(LIDER, true, TipoEnsaio.VOCAL)).thenReturn("Ensaio vocal confirmado. Avisei o pessoal.");

        String resposta = dispatcher.dispatch(LIDER, acao("CONFIRMAR_ENSAIO", "vocal"));

        assertEquals("Ensaio vocal confirmado. Avisei o pessoal.", resposta);
        verify(ciclo).decidir(LIDER, true, TipoEnsaio.VOCAL);
    }

    @Test
    @DisplayName("FR-005/T018: CONFIRMAR_ENSAIO sem tipo chama o serviço com tipo null")
    void confirmar_semTipo() {
        when(ciclo.decidir(LIDER, true, null)).thenReturn("resposta do serviço");

        assertEquals("resposta do serviço", dispatcher.dispatch(LIDER, acao("CONFIRMAR_ENSAIO", "")));
        verify(ciclo).decidir(LIDER, true, null);
    }

    @Test
    @DisplayName("FR-005/T018: CONFIRMAR_ENSAIO com tipo desconhecido chama o serviço com tipo null")
    void confirmar_tipoDesconhecido() {
        when(ciclo.decidir(LIDER, true, null)).thenReturn("resposta do serviço");

        assertEquals("resposta do serviço", dispatcher.dispatch(LIDER, acao("CONFIRMAR_ENSAIO", "jazz")));
        verify(ciclo).decidir(LIDER, true, null);
    }

    @Test
    @DisplayName("FR-005/T018: CANCELAR_ENSAIO chama o serviço com vaiTer=false e devolve a resposta dele")
    void cancelar_comTipo() {
        when(ciclo.decidir(LIDER, false, TipoEnsaio.GERAL)).thenReturn("Ensaio geral cancelado. Avisei o pessoal.");

        String resposta = dispatcher.dispatch(LIDER, acao("CANCELAR_ENSAIO", "geral"));

        assertEquals("Ensaio geral cancelado. Avisei o pessoal.", resposta);
        verify(ciclo).decidir(LIDER, false, TipoEnsaio.GERAL);
    }

    @Test
    @DisplayName("FR-005/T018: CANCELAR_ENSAIO sem tipo chama o serviço com tipo null")
    void cancelar_semTipo() {
        when(ciclo.decidir(LIDER, false, null)).thenReturn("resposta do serviço");

        assertEquals("resposta do serviço", dispatcher.dispatch(LIDER, acao("CANCELAR_ENSAIO", "")));
        verify(ciclo).decidir(LIDER, false, null);
    }

    @Test
    @DisplayName("FR-005/T018: quem não é líder recebe recusa em CONFIRMAR_ENSAIO e em CANCELAR_ENSAIO")
    void naoLider_recebeRecusa() {
        when(ciclo.decidir(any(), anyBoolean(), any())).thenThrow(new NaoAutorizadoException("não"));

        assertEquals(
                "Só admin pode confirmar ou cancelar ensaio, beleza?",
                dispatcher.dispatch("5511999991111", acao("CONFIRMAR_ENSAIO", "")));
        assertEquals(
                "Só admin pode confirmar ou cancelar ensaio, beleza?",
                dispatcher.dispatch("5511999991111", acao("CANCELAR_ENSAIO", "")));
    }

    @Test
    @DisplayName("FR-027/T018: AGENDAR_ENSAIO bloqueado por ensaio do mesmo tipo em votação responde com o aviso")
    void agendar_mesmoTipoAberto_respondeComOAviso() {
        EnsaioDoMesmoTipoAbertoException bloqueio = new EnsaioDoMesmoTipoAbertoException("vocal", "08/11/2026 19:00");
        when(votacao.criarEnsaio(any(), any(), any(), any())).thenThrow(bloqueio);

        String resposta = dispatcher.dispatch(LIDER, agendar("vocal", "15/11/2026 19:00"));

        assertEquals(bloqueio.getMessage(), resposta);
        verifyNoInteractions(ciclo);
    }

    private ClaudeAction acao(String acao, String tipoEnsaio) {
        return ler(
                "{\"acao\":\"" + acao + "\",\"resposta\":\"ok\",\"dados\":{\"tipo_ensaio\":\"" + tipoEnsaio + "\"}}");
    }

    private ClaudeAction agendar(String tipoEnsaio, String opcoesDatas) {
        return ler("{\"acao\":\"AGENDAR_ENSAIO\",\"resposta\":\"ok\",\"dados\":{"
                + "\"opcoes_datas\":\"" + opcoesDatas + "\","
                + "\"tipo_ensaio\":\"" + tipoEnsaio + "\"}}");
    }

    private ClaudeAction ler(String json) {
        try {
            return new ObjectMapper().readValue(json, ClaudeAction.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
