package com.jansen.bot.rehearsal.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.Presenca;
import com.jansen.bot.rehearsal.domain.ResultadoChegada;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import com.jansen.bot.rehearsal.domain.Voto;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Teste de integração do adapter de persistência (T013; contracts/rehearsal-ports.md), contra
 * um Postgres real em container, rodando a migration Flyway. Exige Docker em execução: sem
 * Docker o teste é pulado (não falha), para o hook de testes funcionar localmente; no CI ele roda.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@Import(PostgresRehearsalAdapter.class)
class PostgresRehearsalAdapterTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant CRIADO_EM = Instant.parse("2026-09-20T10:00:00Z");

    @Autowired
    private PostgresRehearsalAdapter adapter;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Test
    @DisplayName("FR-019: salvar + buscarPorId preservam o tipo de cada ensaio (vocal, instrumental, geral)")
    void salvarEBuscarPorId_preservaOTipo() {
        for (TipoEnsaio tipo : TipoEnsaio.values()) {
            Ensaio ensaio = Ensaio.criar(tipo, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

            adapter.salvar(ensaio);

            assertEquals(tipo, adapter.buscarPorId(ensaio.id()).orElseThrow().tipo());
        }
    }

    @Test
    @DisplayName("salvar + buscarPorId devolvem o Ensaio com todos os campos, incluindo o histórico de remarcações")
    void salvarEBuscarPorId_preservaTodosOsCampos() {
        Ensaio salvo = Ensaio.reconstituir(
                "e1",
                TipoEnsaio.GERAL,
                "2026-09-25 19:00",
                "Estúdio X",
                CRIADO_EM,
                CRIADO_EM.plusSeconds(43_200),
                Ensaio.Status.ENCERRADA,
                Ensaio.DecisaoFinal.CONFIRMADO,
                List.of(
                        new Ensaio.Remarcacao("2026-09-26 20:00", Instant.parse("2026-09-20T11:00:00Z")),
                        new Ensaio.Remarcacao("2026-09-27 20:00", Instant.parse("2026-09-20T12:00:00Z"))),
                List.of());

        adapter.salvar(salvo);
        Optional<Ensaio> lido = adapter.buscarPorId("e1");

        assertTrue(lido.isPresent());
        Ensaio e = lido.get();
        assertEquals("e1", e.id());
        assertEquals("2026-09-25 19:00", e.dataHora());
        assertEquals("Estúdio X", e.local());
        assertEquals(CRIADO_EM, e.criadoEm());
        assertEquals(CRIADO_EM.plusSeconds(43_200), e.prazoVotacaoEm());
        assertEquals(Ensaio.Status.ENCERRADA, e.status());
        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, e.decisaoFinal());
        assertEquals(salvo.historicoRemarcacoes(), e.historicoRemarcacoes());
    }

    @Test
    @DisplayName("buscarPorId de um id inexistente devolve Optional vazio")
    void buscarPorId_inexistente_devolveVazio() {
        assertTrue(adapter.buscarPorId("nao-existe").isEmpty());
    }

    @Test
    @DisplayName("buscarComVotacaoAberta devolve só os ensaios com status VOTACAO_ABERTA")
    void buscarComVotacaoAberta_devolveSomenteAbertos() {
        adapter.salvar(Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "A", CRIADO_EM));
        Ensaio encerrado = Ensaio.reconstituir(
                "encerrado",
                TipoEnsaio.GERAL,
                "2026-09-26 19:00",
                "B",
                CRIADO_EM,
                CRIADO_EM.plusSeconds(43_200),
                Ensaio.Status.ENCERRADA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of());
        adapter.salvar(encerrado);

        List<Ensaio> abertos = adapter.buscarComVotacaoAberta();

        assertEquals(1, abertos.size());
        assertEquals("A", abertos.get(0).local());
        assertEquals(Ensaio.Status.VOTACAO_ABERTA, abertos.get(0).status());
    }

    @Test
    @DisplayName("salvar um Ensaio com id já existente atualiza o registro, sem duplicar")
    void salvar_idExistente_atualizaSemDuplicar() {
        adapter.salvar(Ensaio.reconstituir(
                "e2",
                TipoEnsaio.GERAL,
                "2026-09-25 19:00",
                "A",
                CRIADO_EM,
                CRIADO_EM.plusSeconds(43_200),
                Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of()));

        adapter.salvar(Ensaio.reconstituir(
                "e2",
                TipoEnsaio.GERAL,
                "2026-09-25 19:00",
                "A",
                CRIADO_EM,
                CRIADO_EM.plusSeconds(43_200),
                Ensaio.Status.ENCERRADA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of()));

        assertEquals(
                Ensaio.Status.ENCERRADA, adapter.buscarPorId("e2").orElseThrow().status());
        assertTrue(adapter.buscarComVotacaoAberta().isEmpty());
    }

    @Test
    @DisplayName("T022: salvar + buscarPorId preservam os votos do Ensaio")
    void salvarEBuscarPorId_preservaOsVotos() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        ensaio.registrarVoto("11999991111", Voto.Escolha.SIM, CRIADO_EM.plusSeconds(60));
        ensaio.registrarVoto("11999992222", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(120));

        adapter.salvar(ensaio);
        Ensaio lido = adapter.buscarPorId(ensaio.id()).orElseThrow();

        assertEquals(ensaio.votos(), lido.votos());
    }

    @Test
    @DisplayName("T022: salvar de novo um Ensaio cujo voto mudou atualiza o voto, sem duplicar")
    void salvar_votoAlterado_atualizaSemDuplicar() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        ensaio.registrarVoto("11999991111", Voto.Escolha.SIM, CRIADO_EM.plusSeconds(60));
        adapter.salvar(ensaio);

        ensaio.registrarVoto("11999991111", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(120));
        adapter.salvar(ensaio);

        assertEquals(
                ensaio.votos(), adapter.buscarPorId(ensaio.id()).orElseThrow().votos());
    }

    @Test
    @DisplayName("FR-008/FR-009: lembrete enviado e voto NAO_RESPONDEU sem data sobrevivem à persistência")
    void persisteLembreteENaoRespondeu() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        Instant lembrete = CRIADO_EM.plusSeconds(23 * 3600);
        ensaio.registrarLembrete(java.util.Set.of("a"), lembrete);
        ensaio.encerrarPorPrazo(java.util.Set.of("a"), CRIADO_EM.plusSeconds(24 * 3600));

        adapter.salvar(ensaio);
        entityManager.flush();
        entityManager.clear();

        Ensaio lido = adapter.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals(lembrete, lido.lembreteEnviadoEm());
        assertEquals(Ensaio.Status.ENCERRADA, lido.status());
        assertEquals(Voto.Escolha.NAO_RESPONDEU, lido.votos().get(0).escolha());
        assertEquals(null, lido.votos().get(0).respondidoEm());
    }

    @Test
    @DisplayName("FR-013: busca o ensaio mais recente, com ou sem filtro de tipo, inclusive encerrado")
    void buscaOMaisRecente() {
        Ensaio vocal = Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        Ensaio geral = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio X", CRIADO_EM.plusSeconds(60));
        vocal.encerrarPorPrazo(java.util.Set.of(), CRIADO_EM.plusSeconds(24 * 3600));
        adapter.salvar(vocal);
        adapter.salvar(geral);

        assertEquals(geral.id(), adapter.buscarMaisRecente(null).orElseThrow().id());
        assertEquals(
                vocal.id(),
                adapter.buscarMaisRecente(TipoEnsaio.VOCAL).orElseThrow().id());
        assertTrue(adapter.buscarMaisRecente(TipoEnsaio.INSTRUMENTAL).isEmpty());
    }

    @Test
    @DisplayName("FR-014: remarcar apaga os votos antigos no banco e grava o histórico")
    void remarcar_apagaVotosEGravaHistorico() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        ensaio.registrarVoto("a", Voto.Escolha.SIM, CRIADO_EM.plusSeconds(60));
        adapter.salvar(ensaio);
        entityManager.flush();
        entityManager.clear();

        Ensaio lido = adapter.buscarPorId(ensaio.id()).orElseThrow();
        lido.remarcar("2026-09-27 19:00", CRIADO_EM.plusSeconds(120));
        adapter.salvar(lido);
        entityManager.flush();
        entityManager.clear();

        Ensaio relido = adapter.buscarPorId(ensaio.id()).orElseThrow();
        assertEquals("2026-09-27 19:00", relido.dataHora());
        assertTrue(relido.votos().isEmpty());
        assertEquals(1, relido.historicoRemarcacoes().size());
    }

    @Test
    @DisplayName(
            "T005: salvar + buscarPorId preservam inicioEm, encerradoEm, lembretes 24h/2h, REALIZADO, motivos e presenças")
    void salvarEBuscarPorId_preservaCamposDoCicloDoEnsaio() {
        Instant inicio = Instant.parse("2026-12-20T22:00:00Z");
        Instant encerrado = inicio.plusSeconds(7_200);
        Instant lembrete24 = inicio.minusSeconds(24 * 3600);
        Instant lembrete2 = inicio.minusSeconds(2 * 3600);
        Voto comMotivo =
                new Voto("11999991111", "e-ciclo", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(60), "vou trabalhar", false);
        Voto aguardando = new Voto("11999992222", "e-ciclo", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(120), null, true);
        Presenca presenca = new Presenca("11999993333", inicio.plusSeconds(300));
        Ensaio salvo = Ensaio.reconstituicao(
                        "e-ciclo",
                        TipoEnsaio.GERAL,
                        "20/12/2026 19:00",
                        "Estúdio X",
                        CRIADO_EM,
                        CRIADO_EM.plusSeconds(86_400),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.REALIZADO)
                .votos(List.of(comMotivo, aguardando))
                .inicioEm(inicio)
                .encerradoEm(encerrado)
                .lembrete24hEnviadoEm(lembrete24)
                .lembrete2hEnviadoEm(lembrete2)
                .presencas(List.of(presenca))
                .build();

        adapter.salvar(salvo);
        entityManager.flush();
        entityManager.clear();
        Ensaio lido = adapter.buscarPorId("e-ciclo").orElseThrow();

        assertEquals(inicio, lido.inicioEm());
        assertEquals(encerrado, lido.encerradoEm());
        assertEquals(lembrete24, lido.lembrete24hEnviadoEm());
        assertEquals(lembrete2, lido.lembrete2hEnviadoEm());
        assertEquals(Ensaio.DecisaoFinal.REALIZADO, lido.decisaoFinal());
        assertEquals(List.of(comMotivo, aguardando), lido.votos());
        assertEquals("vou trabalhar", lido.votos().get(0).motivo());
        assertTrue(lido.votos().get(1).aguardandoMotivo());
        assertEquals(List.of(presenca), lido.presencas());
    }

    @Test
    @DisplayName("T021: busca o mais recente com decisão PENDENTE, filtra por tipo e ignora CONFIRMADO/CANCELADO")
    void buscaOMaisRecenteComDecisaoPendente() {
        assertTrue(adapter.buscarMaisRecenteComDecisaoPendente(null).isEmpty());

        Ensaio vocalAntigo = Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        Ensaio geralPendente =
                Ensaio.criar(TipoEnsaio.GERAL, "2026-09-26 19:00", "Estúdio X", CRIADO_EM.plusSeconds(60));
        Ensaio vocalConfirmado =
                Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-27 19:00", "Estúdio X", CRIADO_EM.plusSeconds(120));
        Ensaio geralCancelado =
                Ensaio.criar(TipoEnsaio.GERAL, "2026-09-28 19:00", "Estúdio X", CRIADO_EM.plusSeconds(180));
        vocalConfirmado.decidir(true);
        geralCancelado.cancelar();
        adapter.salvar(vocalAntigo);
        adapter.salvar(geralPendente);
        adapter.salvar(vocalConfirmado);
        adapter.salvar(geralCancelado);

        assertEquals(
                geralPendente.id(),
                adapter.buscarMaisRecenteComDecisaoPendente(null).orElseThrow().id());
        assertEquals(
                vocalAntigo.id(),
                adapter.buscarMaisRecenteComDecisaoPendente(TipoEnsaio.VOCAL)
                        .orElseThrow()
                        .id());
        assertEquals(
                geralPendente.id(),
                adapter.buscarMaisRecenteComDecisaoPendente(TipoEnsaio.GERAL)
                        .orElseThrow()
                        .id());
        assertTrue(adapter.buscarMaisRecenteComDecisaoPendente(TipoEnsaio.INSTRUMENTAL)
                .isEmpty());
    }

    @Test
    @DisplayName(
            "T033/FR-009: buscarAguardandoMotivo devolve só ensaio aberto com voto do integrante aguardando motivo")
    void buscarAguardandoMotivo_devolveSoOAguardandoDoIntegranteEmVotacaoAberta() {
        String integrante = "5511999991111";
        Ensaio aguardando = Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-25 19:00", "A", CRIADO_EM);
        aguardando.registrarVoto(integrante, Voto.Escolha.NAO, CRIADO_EM.plusSeconds(60), null);
        Ensaio comMotivo = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-26 19:00", "B", CRIADO_EM);
        comMotivo.registrarVoto(integrante, Voto.Escolha.NAO, CRIADO_EM.plusSeconds(60), "vou trabalhar");
        Ensaio deOutro = Ensaio.criar(TipoEnsaio.INSTRUMENTAL, "2026-09-27 19:00", "C", CRIADO_EM);
        deOutro.registrarVoto("5511999992222", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(60), null);
        Ensaio encerrado = Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-28 19:00", "D", CRIADO_EM);
        encerrado.registrarVoto(integrante, Voto.Escolha.NAO, CRIADO_EM.plusSeconds(60), null);
        encerrado.encerrarSeTodosVotaram(Set.of(integrante));
        adapter.salvar(aguardando);
        adapter.salvar(comMotivo);
        adapter.salvar(deOutro);
        adapter.salvar(encerrado);

        List<Ensaio> encontrados = adapter.buscarAguardandoMotivo(integrante);

        assertEquals(1, encontrados.size());
        assertEquals(aguardando.id(), encontrados.get(0).id());
        assertTrue(encontrados.get(0).votos().get(0).aguardandoMotivo());
    }

    @Test
    @DisplayName("T033/FR-009: o motivo registrado e a marca de aguardando sobrevivem à persistência")
    void salvarEBuscarPorId_preservaMotivoEAguardandoMotivo() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        ensaio.registrarVoto("5511999991111", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(60), "vou trabalhar");
        ensaio.registrarVoto("5511999992222", Voto.Escolha.NAO, CRIADO_EM.plusSeconds(90), null);
        adapter.salvar(ensaio);

        Ensaio lido = adapter.buscarPorId(ensaio.id()).orElseThrow();

        assertEquals(ensaio.votos(), lido.votos());
        assertEquals("vou trabalhar", lido.votos().get(0).motivo());
        assertTrue(lido.votos().get(1).aguardandoMotivo());
    }

    @Test
    @DisplayName("T040/FR-012: buscarConfirmados traz só os CONFIRMADO, em qualquer status da votação")
    void buscarConfirmados_trazSoOsConfirmados() {
        Ensaio pendente = Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-25 19:00", "A", CRIADO_EM);
        Ensaio confirmadoComVotacaoAberta = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-26 19:00", "B", CRIADO_EM);
        confirmadoComVotacaoAberta.decidir(true);
        Ensaio confirmadoEncerrado = Ensaio.criar(TipoEnsaio.INSTRUMENTAL, "2026-09-27 19:00", "C", CRIADO_EM);
        confirmadoEncerrado.decidir(true);
        confirmadoEncerrado.encerrarPorPrazo(Set.of(), CRIADO_EM.plusSeconds(24 * 3600));
        Ensaio cancelado = Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-28 19:00", "D", CRIADO_EM);
        cancelado.cancelar();
        Ensaio realizado = Ensaio.reconstituicao(
                        "realizado",
                        TipoEnsaio.GERAL,
                        "2026-09-29 19:00",
                        "E",
                        CRIADO_EM,
                        CRIADO_EM.plusSeconds(86_400),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.REALIZADO)
                .build();
        adapter.salvar(pendente);
        adapter.salvar(confirmadoComVotacaoAberta);
        adapter.salvar(confirmadoEncerrado);
        adapter.salvar(cancelado);
        adapter.salvar(realizado);

        List<Ensaio> confirmados = adapter.buscarConfirmados();

        assertEquals(
                Set.of(confirmadoComVotacaoAberta.id(), confirmadoEncerrado.id()),
                confirmados.stream().map(Ensaio::id).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, confirmados.size());
    }

    @Test
    @DisplayName("T040/FR-012: buscarConfirmados sem nenhum ensaio confirmado devolve lista vazia")
    void buscarConfirmados_semConfirmados_devolveVazio() {
        adapter.salvar(Ensaio.criar(TipoEnsaio.VOCAL, "2026-09-25 19:00", "A", CRIADO_EM));

        assertTrue(adapter.buscarConfirmados().isEmpty());
    }

    @Test
    @DisplayName("T040/FR-012: a chegada registrada vai e volta do banco com o horário (precisão de microssegundos)")
    void salvarEBuscarPorId_preservaAChegadaComOHorario() {
        String integrante = "1199991111";
        Instant chegada = Instant.parse("2026-12-20T22:05:07.123456Z");
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.VOCAL, "20/12/2026 19:00", "Estúdio X", CRIADO_EM);
        ensaio.registrarVoto(integrante, Voto.Escolha.SIM, CRIADO_EM.plusSeconds(60));
        ensaio.decidir(true);
        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
        assertEquals(ResultadoChegada.REGISTRADA, ensaio.registrarChegada(integrante, chegada));

        adapter.salvar(ensaio);
        entityManager.flush();
        entityManager.clear();
        Ensaio lido = adapter.buscarConfirmados().stream()
                .filter(e -> e.id().equals(ensaio.id()))
                .findFirst()
                .orElseThrow();

        assertEquals(List.of(new Presenca(integrante, chegada)), lido.presencas());
        assertEquals(chegada, lido.presencaDe(integrante).orElseThrow().chegouEm());
    }
}
