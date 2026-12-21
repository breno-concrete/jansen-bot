package com.jansen.bot.rehearsal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.Presenca;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.domain.Voto;
import com.jansen.bot.rehearsal.ports.ClockPort;
import com.jansen.bot.rehearsal.ports.IntegranteRepositoryPort;
import com.jansen.bot.rehearsal.ports.LeaderPolicyPort;
import com.jansen.bot.rehearsal.ports.NotificationPort;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import com.jansen.bot.util.PhoneUtils;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** T016: a líder decide se o ensaio vai acontecer e a banda fica sabendo (FR-004, FR-005). Fakes, sem Mockito. */
class RehearsalLifecycleServiceTest {

    private static final String LIDER = "5511999990000";
    private static final String MEMBRO = "5511999991111";
    private static final String MEMBRO_2 = "5511999992222";
    private static final Instant CRIADO_EM = Instant.parse("2026-09-20T10:00:00Z");
    // 19:00 de 20/12/2026 em São Paulo (UTC-3)
    private static final Instant INICIO = Instant.parse("2026-12-20T22:00:00Z");
    private static final String NAO_INTEGRANTE = "5511977770000";

    private FakeRepositorio repositorio;
    private FakeNotificacao notificacao;
    private RehearsalLifecycleService service;
    /** Relógio ajustável: começa 5 minutos depois do início do ensaio de chegada (19:05 em São Paulo). */
    private AtomicReference<Instant> agora;

    @BeforeEach
    void setUp() {
        agora = new AtomicReference<>(INICIO.plus(Duration.ofMinutes(5)));
        repositorio = new FakeRepositorio();
        notificacao = new FakeNotificacao();
        IntegranteRepositoryPort integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2);
        LeaderPolicyPort politica = telefone -> Set.of(LIDER).contains(telefone);
        ClockPort relogio = agora::get;
        service = new RehearsalLifecycleService(repositorio, notificacao, relogio, politica, integrantes);
    }

    private Ensaio ensaioPendente(TipoEnsaio tipo, String dataHora, Instant criadoEm) {
        Ensaio ensaio = Ensaio.criar(tipo, dataHora, "igreja", criadoEm);
        repositorio.salvar(ensaio);
        return ensaio;
    }

    private Ensaio ensaioNoEstado(TipoEnsaio tipo, Ensaio.DecisaoFinal decisao, Instant criadoEm) {
        Ensaio ensaio = Ensaio.reconstituicao(
                        "id-" + decisao + "-" + criadoEm,
                        tipo,
                        "08/11/2026 19:00",
                        "igreja",
                        criadoEm,
                        criadoEm.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        decisao)
                .build();
        repositorio.salvar(ensaio);
        return ensaio;
    }

    @Test
    @DisplayName("FR-005/T016: 'vai ter' confirma o ensaio pendente, avisa os convocados sem a líder e responde")
    void decidir_vaiTer_confirmaEAvisaOsConvocadosSemALider() {
        Ensaio ensaio = ensaioPendente(TipoEnsaio.VOCAL, "08/11/2026 19:00", CRIADO_EM);

        String resposta = service.decidir(LIDER, true, TipoEnsaio.VOCAL);

        assertEquals("Ensaio vocal confirmado. Avisei o pessoal.", resposta);
        assertEquals(
                Ensaio.DecisaoFinal.CONFIRMADO,
                repositorio.buscarPorId(ensaio.id()).orElseThrow().decisaoFinal());
        assertEquals(1, notificacao.paraTodos.size());
        assertEquals(List.of(MEMBRO, MEMBRO_2), notificacao.paraTodos.get(0).telefones());
        assertEquals(
                """
                *Ensaio vocal mantido*

                Data e hora: 08/11/2026 19:00
                Local: igreja

                A líder confirmou: o ensaio vai acontecer.""",
                notificacao.paraTodos.get(0).mensagem());
    }

    @Test
    @DisplayName("FR-005/T016: 'não vai ter' cancela o ensaio, fecha a votação, avisa os convocados e responde")
    void decidir_naoVaiTer_cancelaEAvisa() {
        Ensaio ensaio = ensaioPendente(TipoEnsaio.VOCAL, "08/11/2026 19:00", CRIADO_EM);

        String resposta = service.decidir(LIDER, false, TipoEnsaio.VOCAL);

        assertEquals("Ensaio vocal cancelado. Avisei o pessoal.", resposta);
        Ensaio salvo = repositorio.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals(Ensaio.DecisaoFinal.CANCELADO, salvo.decisaoFinal());
        assertEquals(Ensaio.Status.ENCERRADA, salvo.status());
        assertEquals(1, notificacao.paraTodos.size());
        assertEquals(List.of(MEMBRO, MEMBRO_2), notificacao.paraTodos.get(0).telefones());
        assertEquals(
                """
                *Ensaio vocal CANCELADO*

                Data e hora: 08/11/2026 19:00
                Local: igreja

                A líder decidiu que o ensaio não vai acontecer.""",
                notificacao.paraTodos.get(0).mensagem());
    }

    @Test
    @DisplayName("FR-005/T016: quem não é líder recebe NaoAutorizadoException e nada é salvo nem enviado")
    void decidir_naoLider_rejeitaSemAlterar() {
        Ensaio ensaio = ensaioPendente(TipoEnsaio.VOCAL, "08/11/2026 19:00", CRIADO_EM);

        assertThrows(NaoAutorizadoException.class, () -> service.decidir(MEMBRO, true, TipoEnsaio.VOCAL));

        assertEquals(Ensaio.DecisaoFinal.PENDENTE, ensaio.decisaoFinal());
        assertEquals(
                Ensaio.DecisaoFinal.PENDENTE,
                repositorio.buscarPorId(ensaio.id()).orElseThrow().decisaoFinal());
        assertEquals(1, repositorio.salvamentos, "só o salvamento da preparação do cenário");
        assertTrue(notificacao.paraTodos.isEmpty());
        assertTrue(notificacao.paraLider.isEmpty());
        assertTrue(notificacao.paraIntegrante.isEmpty());
    }

    @Test
    @DisplayName("FR-005/T016: sem tipo informado, decide o ensaio pendente criado por último")
    void decidir_semTipo_escolheOMaisRecentePendente() {
        Ensaio antigo = ensaioPendente(TipoEnsaio.VOCAL, "08/11/2026 19:00", CRIADO_EM);
        Ensaio recente = ensaioPendente(TipoEnsaio.GERAL, "09/11/2026 19:00", CRIADO_EM.plusSeconds(60));

        String resposta = service.decidir(LIDER, true, null);

        assertEquals("Ensaio geral confirmado. Avisei o pessoal.", resposta);
        assertEquals(
                Ensaio.DecisaoFinal.CONFIRMADO,
                repositorio.buscarPorId(recente.id()).orElseThrow().decisaoFinal());
        assertEquals(
                Ensaio.DecisaoFinal.PENDENTE,
                repositorio.buscarPorId(antigo.id()).orElseThrow().decisaoFinal());
    }

    @Test
    @DisplayName("FR-005/T016: com tipo informado e dois pendentes, decide só o ensaio daquele tipo")
    void decidir_comTipo_escolheOPendenteDoTipo() {
        Ensaio vocal = ensaioPendente(TipoEnsaio.VOCAL, "08/11/2026 19:00", CRIADO_EM);
        Ensaio geral = ensaioPendente(TipoEnsaio.GERAL, "09/11/2026 19:00", CRIADO_EM.plusSeconds(60));

        String resposta = service.decidir(LIDER, false, TipoEnsaio.VOCAL);

        assertEquals("Ensaio vocal cancelado. Avisei o pessoal.", resposta);
        assertEquals(
                Ensaio.DecisaoFinal.CANCELADO,
                repositorio.buscarPorId(vocal.id()).orElseThrow().decisaoFinal());
        assertEquals(
                Ensaio.DecisaoFinal.PENDENTE,
                repositorio.buscarPorId(geral.id()).orElseThrow().decisaoFinal());
    }

    @Test
    @DisplayName("FR-005/T016: ensaio mais recente já CANCELADO ou REALIZADO responde que já está encerrado")
    void decidir_ensaioJaFinal_respondeQueJaEstaEncerrado() {
        for (Ensaio.DecisaoFinal decisao : List.of(Ensaio.DecisaoFinal.CANCELADO, Ensaio.DecisaoFinal.REALIZADO)) {
            setUp();
            Ensaio ensaio = ensaioNoEstado(TipoEnsaio.VOCAL, decisao, CRIADO_EM);
            int salvamentosAntes = repositorio.salvamentos;

            String resposta = service.decidir(LIDER, true, TipoEnsaio.VOCAL);

            assertEquals("O ensaio vocal de 08/11/2026 19:00 já está encerrado. Nada mudou.", resposta, decisao.name());
            assertEquals(decisao, ensaio.decisaoFinal());
            assertEquals(salvamentosAntes, repositorio.salvamentos);
            assertTrue(notificacao.paraTodos.isEmpty());
        }
    }

    @Test
    @DisplayName("FR-005/T016: sem nenhum ensaio, responde que não achou ensaio esperando a decisão")
    void decidir_semEnsaio_respondeQueNaoAchou() {
        String resposta = service.decidir(LIDER, true, null);

        assertEquals("Não achei ensaio esperando a sua decisão.", resposta);
        assertEquals(0, repositorio.salvamentos);
        assertTrue(notificacao.paraTodos.isEmpty());
    }

    @Test
    @DisplayName("FR-005/T016: ensaio mais recente já CONFIRMADO também responde que não achou, sem salvar nem avisar")
    void decidir_soConfirmado_respondeQueNaoAchou() {
        Ensaio ensaio = ensaioNoEstado(TipoEnsaio.VOCAL, Ensaio.DecisaoFinal.CONFIRMADO, CRIADO_EM);

        String resposta = service.decidir(LIDER, true, TipoEnsaio.VOCAL);

        assertEquals("Não achei ensaio esperando a sua decisão.", resposta);
        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, ensaio.decisaoFinal());
        assertEquals(1, repositorio.salvamentos, "só o salvamento da preparação do cenário");
        assertTrue(notificacao.paraTodos.isEmpty());
    }

    // ---- T039: chegada (FR-012 a FR-015, FR-026) ----

    private Ensaio ensaioConfirmado(TipoEnsaio tipo, Instant inicio, String... quemVotouSim) {
        Voto[] votos = java.util.Arrays.stream(quemVotouSim)
                .map(telefone -> votoDe(telefone, tipo, inicio, Voto.Escolha.SIM))
                .toArray(Voto[]::new);
        return ensaioConfirmadoComVotos(tipo, inicio, votos);
    }

    private static Voto votoDe(String telefone, TipoEnsaio tipo, Instant inicio, Voto.Escolha escolha) {
        return new Voto(PhoneUtils.normalize(telefone), "chegada-" + tipo + "-" + inicio, escolha, CRIADO_EM);
    }

    private Ensaio ensaioConfirmadoComVotos(TipoEnsaio tipo, Instant inicio, Voto... votos) {
        Ensaio ensaio = Ensaio.reconstituicao(
                        "chegada-" + tipo + "-" + inicio,
                        tipo,
                        "20/12/2026 19:00",
                        "igreja",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.CONFIRMADO)
                .inicioEm(inicio)
                .votos(List.of(votos))
                .build();
        repositorio.salvar(ensaio);
        return ensaio;
    }

    private List<Presenca> presencasSalvas(Ensaio ensaio) {
        return repositorio.buscarPorId(ensaio.id()).orElseThrow().presencas();
    }

    private void assertNadaEnviado() {
        assertTrue(notificacao.paraIntegrante.isEmpty());
        assertTrue(notificacao.paraTodos.isEmpty());
        assertTrue(notificacao.paraLider.isEmpty());
    }

    @Test
    @DisplayName(
            "FR-012/T039: dentro da janela, quem votou sim tem a chegada gravada e a resposta traz o horário de São Paulo")
    void registrarChegada_dentroDaJanela_registraEResponde() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Chegada registrada às 19:05 no ensaio vocal.", resposta);
        assertEquals(List.of(new Presenca(PhoneUtils.normalize(MEMBRO), agora.get())), presencasSalvas(ensaio));
        assertEquals(salvamentosAntes + 1, repositorio.salvamentos);
        assertNadaEnviado();
    }

    @Test
    @DisplayName("FR-013/T039: meia hora antes do horário marcado a chegada já é registrada")
    void registrarChegada_meiaHoraAntes_registra() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.GERAL, INICIO, MEMBRO);
        agora.set(INICIO.minus(Duration.ofMinutes(30)));

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Chegada registrada às 18:30 no ensaio geral.", resposta);
        assertEquals(1, presencasSalvas(ensaio).size());
    }

    @Test
    @DisplayName("data-model.md/T039: o telefone que chega formatado é normalizado ao gravar a presença")
    void registrarChegada_normalizaOTelefone() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);

        String resposta = service.registrarChegada("(55) 11 99999-1111", null);

        assertEquals("Chegada registrada às 19:05 no ensaio vocal.", resposta);
        assertEquals(
                PhoneUtils.normalize(MEMBRO), presencasSalvas(ensaio).get(0).integranteId());
    }

    @Test
    @DisplayName("FR-015/T039: a segunda chegada mantém o primeiro horário, avisa e não salva de novo")
    void registrarChegada_repetida_mantemOPrimeiroHorario() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        service.registrarChegada(MEMBRO, null);
        int salvamentosAntes = repositorio.salvamentos;
        Instant primeira = agora.get();
        agora.set(INICIO.plus(Duration.ofMinutes(20)));

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Sua chegada no ensaio vocal já estava registrada às 19:05.", resposta);
        assertEquals(List.of(new Presenca(PhoneUtils.normalize(MEMBRO), primeira)), presencasSalvas(ensaio));
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @ParameterizedTest(name = "voto {0}")
    @EnumSource(
            value = Voto.Escolha.class,
            names = {"NAO", "NAO_RESPONDEU"})
    @DisplayName("FR-012/T039: quem votou não (ou não respondeu) não registra e é avisado, sem salvar")
    void registrarChegada_votoNaoSim_respondeQueNaoConfirmou(Voto.Escolha escolha) {
        Ensaio ensaio =
                ensaioConfirmadoComVotos(TipoEnsaio.VOCAL, INICIO, votoDe(MEMBRO_2, TipoEnsaio.VOCAL, INICIO, escolha));
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada(MEMBRO_2, null);

        assertEquals("Só quem confirmou presença registra chegada. Sua chegada não foi registrada.", resposta);
        assertTrue(presencasSalvas(ensaio).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName(
            "FR-012/T039: integrante sem voto, com o telefone formatado, também recebe o aviso de que não confirmou")
    void registrarChegada_semVoto_respondeQueNaoConfirmou() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada("(11) 99999-2222", null);

        assertEquals("Só quem confirmou presença registra chegada. Sua chegada não foi registrada.", resposta);
        assertTrue(presencasSalvas(ensaio).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-014/T039: sem nenhum ensaio na janela, responde que não há ensaio agora e não salva")
    void registrarChegada_semEnsaioNaJanela_respondeQueNaoHaEnsaio() {
        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Não há ensaio acontecendo agora. Sua chegada não foi registrada.", resposta);
        assertEquals(0, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-014/T039: com tipo informado, a resposta de fora da janela cita o tipo")
    void registrarChegada_semEnsaioNaJanelaComTipo_citaOTipo() {
        String resposta = service.registrarChegada(MEMBRO, TipoEnsaio.VOCAL);

        assertEquals("Não há ensaio vocal acontecendo agora. Sua chegada não foi registrada.", resposta);
        assertEquals(0, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-014/T039: ensaio confirmado cuja janela ainda não abriu ou já fechou (+3h) não conta")
    void registrarChegada_ensaioConfirmadoForaDaJanela_naoConta() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        int salvamentosAntes = repositorio.salvamentos;

        agora.set(INICIO.minus(Duration.ofMinutes(30)).minusSeconds(1));
        assertEquals(
                "Não há ensaio acontecendo agora. Sua chegada não foi registrada.",
                service.registrarChegada(MEMBRO, null));

        agora.set(INICIO.plus(Duration.ofHours(3)));
        assertEquals(
                "Não há ensaio acontecendo agora. Sua chegada não foi registrada.",
                service.registrarChegada(MEMBRO, null));

        assertTrue(presencasSalvas(ensaio).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-014/T039: ensaio ainda PENDENTE (sem confirmação da líder) não conta, mesmo com voto sim")
    void registrarChegada_ensaioPendente_naoConta() {
        Ensaio pendente = Ensaio.reconstituicao(
                        "pendente",
                        TipoEnsaio.VOCAL,
                        "20/12/2026 19:00",
                        "igreja",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.PENDENTE)
                .inicioEm(INICIO)
                .votos(List.of(votoDe(MEMBRO, TipoEnsaio.VOCAL, INICIO, Voto.Escolha.SIM)))
                .build();
        repositorio.salvar(pendente);
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Não há ensaio acontecendo agora. Sua chegada não foi registrada.", resposta);
        assertTrue(presencasSalvas(pendente).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-026/T039: a líder não registra chegada, mesmo com voto sim; nada é salvo")
    void registrarChegada_lider_naoRegistra() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, LIDER, MEMBRO);
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada(LIDER, null);

        assertEquals("A líder não registra chegada. Nada foi registrado.", resposta);
        assertTrue(presencasSalvas(ensaio).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-026/T039: a líder recebe o mesmo texto mesmo sem ensaio na janela")
    void registrarChegada_liderSemEnsaio_naoRegistra() {
        assertEquals("A líder não registra chegada. Nada foi registrado.", service.registrarChegada(LIDER, null));
        assertEquals(0, repositorio.salvamentos);
    }

    @Test
    @DisplayName("T039: quem não está no cadastro recebe texto vazio (o bot não responde) e nada é salvo")
    void registrarChegada_naoIntegrante_respondeVazio() {
        Ensaio ensaio = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        int salvamentosAntes = repositorio.salvamentos;

        assertEquals("", service.registrarChegada(NAO_INTEGRANTE, null));
        assertEquals("", service.registrarChegada(NAO_INTEGRANTE, TipoEnsaio.VOCAL));

        assertTrue(presencasSalvas(ensaio).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
        assertNadaEnviado();
    }

    @Test
    @DisplayName("T039: quem não está no cadastro também recebe vazio quando não há ensaio na janela")
    void registrarChegada_naoIntegranteSemEnsaio_respondeVazio() {
        assertEquals("", service.registrarChegada(NAO_INTEGRANTE, null));
    }

    @Test
    @DisplayName("FR-012/T039: ensaio em que a pessoa votou não não atrapalha outro ensaio em que ela votou sim")
    void registrarChegada_outroEnsaioComNao_registraNoQueDisseSim() {
        Ensaio vocal = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        Ensaio geral = ensaioConfirmadoComVotos(
                TipoEnsaio.GERAL, INICIO, votoDe(MEMBRO, TipoEnsaio.GERAL, INICIO, Voto.Escolha.NAO));

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Chegada registrada às 19:05 no ensaio vocal.", resposta);
        assertEquals(1, presencasSalvas(vocal).size());
        assertTrue(presencasSalvas(geral).isEmpty());
    }

    @Test
    @DisplayName("FR-014/T039: ensaio confirmado de outro dia, fora da janela, não atrapalha o de agora")
    void registrarChegada_ensaioDeOutroDia_naoAtrapalha() {
        Ensaio ontem = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO.minus(Duration.ofDays(1)), MEMBRO);
        Ensaio hoje = ensaioConfirmado(TipoEnsaio.GERAL, INICIO, MEMBRO);

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Chegada registrada às 19:05 no ensaio geral.", resposta);
        assertTrue(presencasSalvas(ontem).isEmpty());
        assertEquals(1, presencasSalvas(hoje).size());
    }

    private Ensaio duasJanelasAbertas(
            TipoEnsaio primeiro, Instant inicioDoPrimeiro, TipoEnsaio segundo, Instant inicioDoSegundo) {
        ensaioConfirmado(segundo, inicioDoSegundo, MEMBRO);
        return ensaioConfirmado(primeiro, inicioDoPrimeiro, MEMBRO);
    }

    @Test
    @DisplayName(
            "FR-012/T039: duas janelas abertas de tipos diferentes e sem tipo na mensagem: pergunta qual, nada salvo")
    void registrarChegada_duasJanelasSemTipo_perguntaQual() {
        // o geral é gravado antes: a ordem da lista deve ser a do início, não a do repositório
        Ensaio vocal =
                duasJanelasAbertas(TipoEnsaio.VOCAL, INICIO, TipoEnsaio.GERAL, INICIO.plus(Duration.ofMinutes(30)));
        agora.set(INICIO.plus(Duration.ofMinutes(45)));
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals(
                "Há mais de um ensaio acontecendo agora: vocal, geral.\n"
                        + "Em qual você chegou? Responda com o tipo. Exemplo: *cheguei vocal*.",
                resposta);
        assertTrue(presencasSalvas(vocal).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName("FR-012/T039: com o tipo informado, a chegada vale só para o ensaio daquele tipo")
    void registrarChegada_duasJanelasComTipo_registraSoNoCerto() {
        Ensaio vocal =
                duasJanelasAbertas(TipoEnsaio.VOCAL, INICIO, TipoEnsaio.GERAL, INICIO.plus(Duration.ofMinutes(30)));
        Ensaio geral = repositorio.buscarConfirmados().stream()
                .filter(e -> e.tipo() == TipoEnsaio.GERAL)
                .findFirst()
                .orElseThrow();
        agora.set(INICIO.plus(Duration.ofMinutes(45)));

        String resposta = service.registrarChegada(MEMBRO, TipoEnsaio.GERAL);

        assertEquals("Chegada registrada às 19:45 no ensaio geral.", resposta);
        assertEquals(1, presencasSalvas(geral).size());
        assertTrue(presencasSalvas(vocal).isEmpty());
    }

    @Test
    @DisplayName(
            "FR-014/T039: tipo informado sem ensaio daquele tipo na janela responde que não há ensaio daquele tipo")
    void registrarChegada_tipoSemEnsaioNaJanela_respondeForaComTipo() {
        Ensaio vocal = ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);
        int salvamentosAntes = repositorio.salvamentos;

        String resposta = service.registrarChegada(MEMBRO, TipoEnsaio.INSTRUMENTAL);

        assertEquals("Não há ensaio instrumental acontecendo agora. Sua chegada não foi registrada.", resposta);
        assertTrue(presencasSalvas(vocal).isEmpty());
        assertEquals(salvamentosAntes, repositorio.salvamentos);
    }

    @Test
    @DisplayName("T039: dois ensaios do mesmo tipo na janela: a chegada vai para o que começou primeiro")
    void registrarChegada_doisDoMesmoTipo_vaiParaOQueComecouPrimeiro() {
        Ensaio primeiro =
                duasJanelasAbertas(TipoEnsaio.VOCAL, INICIO, TipoEnsaio.VOCAL, INICIO.plus(Duration.ofHours(1)));
        Ensaio segundo = repositorio.buscarConfirmados().stream()
                .filter(e -> !e.id().equals(primeiro.id()))
                .findFirst()
                .orElseThrow();
        agora.set(INICIO.plus(Duration.ofMinutes(45)));

        String resposta = service.registrarChegada(MEMBRO, null);

        assertEquals("Chegada registrada às 19:45 no ensaio vocal.", resposta);
        assertEquals(1, presencasSalvas(primeiro).size());
        assertTrue(presencasSalvas(segundo).isEmpty());
    }

    @Test
    @DisplayName("T039: a chegada não usa o NotificationPort: a resposta só volta como retorno")
    void registrarChegada_naoUsaNotificacao() {
        ensaioConfirmado(TipoEnsaio.VOCAL, INICIO, MEMBRO);

        service.registrarChegada(MEMBRO, null);
        service.registrarChegada(MEMBRO, null);
        service.registrarChegada(MEMBRO_2, null);
        service.registrarChegada(LIDER, null);

        assertNadaEnviado();
    }

    @Test
    @DisplayName("P-036/T039: duas chegadas simultâneas de integrantes diferentes não se sobrescrevem")
    @Timeout(30)
    void registrarChegada_simultaneas_nenhumaSePerde() throws Exception {
        RepositorioQueDevolveCopias repositorioComCopias = new RepositorioQueDevolveCopias();
        ClockPort relogio = agora::get;
        LeaderPolicyPort politica = telefone -> Set.of(LIDER).contains(telefone);
        RehearsalLifecycleService concorrente = new RehearsalLifecycleService(
                repositorioComCopias, notificacao, relogio, politica, new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2));
        Ensaio ensaio = Ensaio.reconstituicao(
                        "chegada-simultanea",
                        TipoEnsaio.VOCAL,
                        "20/12/2026 19:00",
                        "igreja",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.CONFIRMADO)
                .inicioEm(INICIO)
                .votos(List.of(
                        new Voto(PhoneUtils.normalize(MEMBRO), "chegada-simultanea", Voto.Escolha.SIM, CRIADO_EM),
                        new Voto(PhoneUtils.normalize(MEMBRO_2), "chegada-simultanea", Voto.Escolha.SIM, CRIADO_EM)))
                .build();
        repositorioComCopias.salvar(ensaio);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch largada = new CountDownLatch(1);
            Future<String> primeira = pool.submit(() -> {
                largada.await();
                return concorrente.registrarChegada(MEMBRO, null);
            });
            Future<String> segunda = pool.submit(() -> {
                largada.await();
                return concorrente.registrarChegada(MEMBRO_2, null);
            });
            largada.countDown();

            assertEquals("Chegada registrada às 19:05 no ensaio vocal.", primeira.get(10, TimeUnit.SECONDS));
            assertEquals("Chegada registrada às 19:05 no ensaio vocal.", segunda.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }

        assertEquals(
                Set.of(PhoneUtils.normalize(MEMBRO), PhoneUtils.normalize(MEMBRO_2)),
                repositorioComCopias.buscarPorId("chegada-simultanea").orElseThrow().presencas().stream()
                        .map(Presenca::integranteId)
                        .collect(Collectors.toSet()));
    }

    /**
     * Como o banco: cada busca devolve cópias do ensaio e o salvar regrava o ensaio inteiro. A pausa depois de ler
     * dá tempo de a outra chegada ler o mesmo estado, o que faria uma sobrescrever a outra sem o controle do serviço.
     */
    static class RepositorioQueDevolveCopias extends FakeRepositorio {

        @Override
        public synchronized void salvar(Ensaio ensaio) {
            super.salvar(ensaio);
        }

        @Override
        public List<Ensaio> buscarConfirmados() {
            List<Ensaio> copias;
            synchronized (this) {
                copias = super.buscarConfirmados().stream()
                        .map(RepositorioQueDevolveCopias::copiar)
                        .toList();
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return copias;
        }

        @Override
        public synchronized Optional<Ensaio> buscarPorId(String ensaioId) {
            return super.buscarPorId(ensaioId).map(RepositorioQueDevolveCopias::copiar);
        }

        private static Ensaio copiar(Ensaio e) {
            return Ensaio.reconstituicao(
                            e.id(),
                            e.tipo(),
                            e.dataHora(),
                            e.local(),
                            e.criadoEm(),
                            e.prazoVotacaoEm(),
                            e.status(),
                            e.decisaoFinal())
                    .votos(e.votos())
                    .presencas(e.presencas())
                    .inicioEm(e.inicioEm())
                    .build();
        }
    }

    // ---- fakes ----

    static class FakeRepositorio implements RehearsalRepositoryPort {
        final List<Ensaio> salvos = new ArrayList<>();
        int salvamentos;

        @Override
        public void salvar(Ensaio ensaio) {
            salvamentos++;
            salvos.remove(ensaio);
            salvos.add(ensaio);
        }

        @Override
        public Optional<Ensaio> buscarPorId(String ensaioId) {
            return salvos.stream().filter(e -> e.id().equals(ensaioId)).findFirst();
        }

        @Override
        public List<Ensaio> buscarComVotacaoAberta() {
            return salvos.stream()
                    .filter(e -> e.status() == Ensaio.Status.VOTACAO_ABERTA)
                    .toList();
        }

        @Override
        public List<Ensaio> buscarAguardandoMotivo(String integranteId) {
            return buscarComVotacaoAberta().stream()
                    .filter(e -> e.votos().stream()
                            .anyMatch(v -> v.integranteId().equals(integranteId) && v.aguardandoMotivo()))
                    .toList();
        }

        @Override
        public List<Ensaio> buscarConfirmados() {
            return salvos.stream()
                    .filter(e -> e.decisaoFinal() == Ensaio.DecisaoFinal.CONFIRMADO)
                    .toList();
        }

        @Override
        public Optional<Ensaio> buscarMaisRecente(TipoEnsaio tipo) {
            return salvos.stream()
                    .filter(e -> tipo == null || e.tipo() == tipo)
                    .max(Comparator.comparing(Ensaio::criadoEm));
        }

        @Override
        public Optional<Ensaio> buscarMaisRecenteComDecisaoPendente(TipoEnsaio tipo) {
            return salvos.stream()
                    .filter(e -> e.decisaoFinal() == Ensaio.DecisaoFinal.PENDENTE)
                    .filter(e -> tipo == null || e.tipo() == tipo)
                    .max(Comparator.comparing(Ensaio::criadoEm));
        }
    }

    record Notificacao(List<String> telefones, String mensagem) {}

    static class FakeNotificacao implements NotificationPort {
        final List<String> paraIntegrante = new ArrayList<>();
        final List<Notificacao> paraTodos = new ArrayList<>();
        final List<String> paraLider = new ArrayList<>();

        @Override
        public void notificarIntegrante(String telefone, String mensagem) {
            paraIntegrante.add(telefone + ": " + mensagem);
        }

        @Override
        public void notificarTodos(List<String> telefones, String mensagem) {
            paraTodos.add(new Notificacao(telefones, mensagem));
        }

        @Override
        public void notificarLider(String mensagem) {
            paraLider.add(mensagem);
        }
    }

    static class FakeIntegrantes implements IntegranteRepositoryPort {
        private final List<String> telefones;

        FakeIntegrantes(String... telefones) {
            this.telefones = List.of(telefones);
        }

        @Override
        public List<String> buscarTelefonesElegiveis(TipoEnsaio tipo) {
            return telefones;
        }

        @Override
        public Map<String, String> buscarNomesElegiveis(TipoEnsaio tipo) {
            Map<String, String> nomes = new LinkedHashMap<>();
            telefones.forEach(telefone -> nomes.put(telefone, "Nome " + telefone));
            return nomes;
        }
    }
}
