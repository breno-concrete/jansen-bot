package com.jansen.bot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jansen.bot.client.EvolutionClient;
import com.jansen.bot.config.AppProperties;
import com.jansen.bot.exception.DataHoraInvalidaException;
import com.jansen.bot.exception.EnsaioNaoEncontradoException;
import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.model.ClaudeAction;
import com.jansen.bot.rehearsal.application.RehearsalVotingService;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.repository.GoogleSheetsRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** T051: REMARCAR_ENSAIO passa pelo RehearsalVotingService (FR-013, FR-015). */
@ExtendWith(MockitoExtension.class)
class ActionDispatcherRemarcarEnsaioTest {

    private static final String LIDER = "5511999990000";
    private static final String DATA_HORA = "08/11/2026 19:00";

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

    @InjectMocks
    private ActionDispatcher dispatcher;

    @Test
    @DisplayName("FR-013: com tipo, remarca aquele tipo e a resposta diz qual ensaio foi remarcado")
    void remarcar_comTipo() {
        when(votacao.remarcar(LIDER, TipoEnsaio.VOCAL, DATA_HORA))
                .thenReturn(Ensaio.criar(TipoEnsaio.VOCAL, DATA_HORA, "igreja", Instant.now()));

        String resposta = dispatcher.dispatch(LIDER, acao("vocal", DATA_HORA));

        assertEquals("Ensaio vocal remarcado para 08/11/2026 19:00. Avisei o pessoal e a votação recomeçou.", resposta);
    }

    @Test
    @DisplayName("FR-013: sem tipo, o serviço recebe null e escolhe o ensaio mais recente")
    void remarcar_semTipo() {
        when(votacao.remarcar(LIDER, null, DATA_HORA))
                .thenReturn(Ensaio.criar(TipoEnsaio.GERAL, DATA_HORA, "igreja", Instant.now()));

        String resposta = dispatcher.dispatch(LIDER, acao("", DATA_HORA));

        assertEquals("Ensaio geral remarcado para 08/11/2026 19:00. Avisei o pessoal e a votação recomeçou.", resposta);
    }

    @Test
    @DisplayName("FR-002: sem data e hora, não remarca e pede esclarecimento")
    void remarcar_semDataHora() {
        String resposta = dispatcher.dispatch(LIDER, acao("", ""));

        assertEquals(
                "Não consegui entender a nova data e o horário. Pode mandar de novo? Exemplo: 25/10 às 19:00.",
                resposta);
        verifyNoInteractions(votacao);
    }

    @Test
    @DisplayName("T006: data que o serviço não consegue entender pede esclarecimento")
    void remarcar_dataInvalida_pedeEsclarecimento() {
        when(votacao.remarcar(any(), any(), any())).thenThrow(new DataHoraInvalidaException("amanhã"));

        assertEquals(
                "Não consegui entender a nova data e o horário. Pode mandar de novo? Exemplo: 25/10 às 19:00.",
                dispatcher.dispatch(LIDER, acao("", "amanhã")));
    }

    @Test
    @DisplayName("FR-015: quem não é líder recebe recusa")
    void remarcar_naoLider() {
        when(votacao.remarcar(any(), any(), any())).thenThrow(new NaoAutorizadoException("não"));

        assertEquals(
                "Só admin pode remarcar ensaio, beleza?", dispatcher.dispatch("5511999991111", acao("", DATA_HORA)));
    }

    @Test
    @DisplayName("FR-013: sem ensaio para remarcar, avisa a líder")
    void remarcar_semEnsaio() {
        when(votacao.remarcar(any(), any(), any())).thenThrow(new EnsaioNaoEncontradoException("x"));

        assertEquals("Não achei ensaio para remarcar.", dispatcher.dispatch(LIDER, acao("", DATA_HORA)));
    }

    private ClaudeAction acao(String tipoEnsaio, String opcoesDatas) {
        String json = "{\"acao\":\"REMARCAR_ENSAIO\",\"resposta\":\"ok\",\"dados\":{"
                + "\"opcoes_datas\":\"" + opcoesDatas + "\","
                + "\"tipo_ensaio\":\"" + tipoEnsaio + "\"}}";
        try {
            return new ObjectMapper().readValue(json, ClaudeAction.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("T054: STATUS_PRESENCA usa os votos novos, com o tipo pedido")
    void statusPresenca_usaVotosNovos() {
        when(votacao.resumoDePresenca(TipoEnsaio.VOCAL)).thenReturn(Optional.of("resumo"));

        assertEquals("resumo", dispatcher.dispatch(LIDER, status("vocal")));
    }

    @Test
    @DisplayName("T054: STATUS_PRESENCA sem ensaio avisa que não achou")
    void statusPresenca_semEnsaio() {
        when(votacao.resumoDePresenca(null)).thenReturn(Optional.empty());

        assertEquals("Não achei ensaio agendado 🤷", dispatcher.dispatch(LIDER, status("")));
    }

    private ClaudeAction status(String tipoEnsaio) {
        String json =
                "{\"acao\":\"STATUS_PRESENCA\",\"resposta\":\"ok\",\"dados\":{\"tipo_ensaio\":\"" + tipoEnsaio + "\"}}";
        try {
            return new ObjectMapper().readValue(json, ClaudeAction.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
