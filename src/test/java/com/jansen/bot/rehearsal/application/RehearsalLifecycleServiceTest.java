package com.jansen.bot.rehearsal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jansen.bot.exception.NaoAutorizadoException;
import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.ports.IntegranteRepositoryPort;
import com.jansen.bot.rehearsal.ports.LeaderPolicyPort;
import com.jansen.bot.rehearsal.ports.NotificationPort;
import com.jansen.bot.rehearsal.ports.RehearsalRepositoryPort;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T016: a líder decide se o ensaio vai acontecer e a banda fica sabendo (FR-004, FR-005). Fakes, sem Mockito. */
class RehearsalLifecycleServiceTest {

    private static final String LIDER = "5511999990000";
    private static final String MEMBRO = "5511999991111";
    private static final String MEMBRO_2 = "5511999992222";
    private static final Instant CRIADO_EM = Instant.parse("2026-09-20T10:00:00Z");

    private FakeRepositorio repositorio;
    private FakeNotificacao notificacao;
    private RehearsalLifecycleService service;

    @BeforeEach
    void setUp() {
        repositorio = new FakeRepositorio();
        notificacao = new FakeNotificacao();
        IntegranteRepositoryPort integrantes = new FakeIntegrantes(LIDER, MEMBRO, MEMBRO_2);
        LeaderPolicyPort politica = telefone -> Set.of(LIDER).contains(telefone);
        service = new RehearsalLifecycleService(repositorio, notificacao, politica, integrantes);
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
