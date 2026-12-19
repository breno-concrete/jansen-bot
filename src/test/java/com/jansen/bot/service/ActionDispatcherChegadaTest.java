package com.jansen.bot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jansen.bot.client.EvolutionClient;
import com.jansen.bot.config.AppProperties;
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

/** T040: REGISTRAR_CHEGADA passa pelo RehearsalLifecycleService, não mais pelo ArrivalService (FR-012). */
@ExtendWith(MockitoExtension.class)
class ActionDispatcherChegadaTest {

    private static final String MEMBRO = "5511999991111";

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
    @DisplayName(
            "FR-012/T040: REGISTRAR_CHEGADA com tipo chama o serviço de ciclo com o tipo e devolve a resposta dele")
    void registrarChegada_comTipo() {
        when(ciclo.registrarChegada(MEMBRO, TipoEnsaio.VOCAL))
                .thenReturn("Chegada registrada às 19:05 no ensaio vocal.");

        String resposta = dispatcher.dispatch(MEMBRO, acao("{\"tipo_ensaio\":\"vocal\"}"));

        assertEquals("Chegada registrada às 19:05 no ensaio vocal.", resposta);
        verify(ciclo).registrarChegada(MEMBRO, TipoEnsaio.VOCAL);
        verifyNoInteractions(arrivalService);
    }

    @Test
    @DisplayName("FR-012/T040: REGISTRAR_CHEGADA sem tipo chama o serviço de ciclo com tipo null")
    void registrarChegada_semTipo() {
        when(ciclo.registrarChegada(MEMBRO, null)).thenReturn("resposta do serviço");

        String resposta = dispatcher.dispatch(MEMBRO, acao("{\"tipo_ensaio\":\"\"}"));

        assertEquals("resposta do serviço", resposta);
        verify(ciclo).registrarChegada(MEMBRO, null);
        verifyNoInteractions(arrivalService);
    }

    @Test
    @DisplayName("FR-012/T040: REGISTRAR_CHEGADA com dados null também chama o serviço de ciclo com tipo null")
    void registrarChegada_dadosNulos() {
        when(ciclo.registrarChegada(MEMBRO, null)).thenReturn("resposta do serviço");

        String resposta = dispatcher.dispatch(MEMBRO, acao(null));

        assertEquals("resposta do serviço", resposta);
        verify(ciclo).registrarChegada(MEMBRO, null);
        verifyNoInteractions(arrivalService);
    }

    @Test
    @DisplayName("FR-012/T040: a resposta vazia do serviço (não é integrante) é devolvida como vazia, não como null")
    void registrarChegada_respostaVazia() {
        when(ciclo.registrarChegada(MEMBRO, null)).thenReturn("");

        assertEquals("", dispatcher.dispatch(MEMBRO, acao(null)));
        verifyNoInteractions(arrivalService);
    }

    private ClaudeAction acao(String dadosJson) {
        String dados = dadosJson == null ? "null" : dadosJson;
        try {
            return new ObjectMapper()
                    .readValue(
                            "{\"acao\":\"REGISTRAR_CHEGADA\",\"resposta\":\"ok\",\"dados\":" + dados + "}",
                            ClaudeAction.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
