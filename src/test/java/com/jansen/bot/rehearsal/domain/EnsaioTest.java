package com.jansen.bot.rehearsal.domain;

import static org.junit.jupiter.api.Assertions.*;

import com.jansen.bot.exception.DataHoraInvalidaException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class EnsaioTest {

    private static final Instant CRIADO_EM = Instant.parse("2026-09-20T10:00:00Z");

    @Test
    @DisplayName("FR-019: o tipo informado (vocal, instrumental ou geral) é preservado no ensaio criado")
    void criar_preservaOTipoInformado() {
        for (TipoEnsaio tipo : TipoEnsaio.values()) {
            Ensaio ensaio = Ensaio.criar(tipo, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

            assertEquals(tipo, ensaio.tipo());
        }
    }

    @Test
    @DisplayName("FR-019: o tipo do ensaio reconstituído (ex.: lido da persistência) é preservado")
    void reconstituir_preservaOTipo() {
        Ensaio ensaio = Ensaio.reconstituir(
                "id-1",
                TipoEnsaio.VOCAL,
                "2026-09-25 19:00",
                "Estúdio X",
                CRIADO_EM,
                CRIADO_EM.plus(Duration.ofHours(24)),
                Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of());

        assertEquals(TipoEnsaio.VOCAL, ensaio.tipo());
    }

    @Test
    @DisplayName("FR-019: o tipo é obrigatório, criar e reconstituir rejeitam tipo nulo")
    void tipoNulo_ehRejeitado() {
        assertThrows(NullPointerException.class, () -> Ensaio.criar(null, "2026-09-25 19:00", "Estúdio X", CRIADO_EM));
        assertThrows(
                NullPointerException.class,
                () -> Ensaio.reconstituir(
                        "id-1",
                        null,
                        "2026-09-25 19:00",
                        "Estúdio X",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.VOTACAO_ABERTA,
                        Ensaio.DecisaoFinal.PENDENTE,
                        List.of(),
                        List.of()));
    }

    @Test
    @DisplayName("FR-019: TipoEnsaio tem exatamente VOCAL, INSTRUMENTAL e GERAL")
    void tipoEnsaio_valores() {
        assertEquals(
                List.of("VOCAL", "INSTRUMENTAL", "GERAL"),
                java.util.Arrays.stream(TipoEnsaio.values()).map(Enum::name).toList());
    }

    @Test
    @DisplayName("FR-007: ensaio criado nasce com votação aberta")
    void criar_nasceComVotacaoAberta() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
    }

    @Test
    @DisplayName("FR-007: prazo de votação é criadoEm + 24h")
    void criar_prazoDeVotacaoEhCriadoEmMais24Horas() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        assertEquals(CRIADO_EM, ensaio.criadoEm());
        assertEquals(CRIADO_EM.plus(Duration.ofHours(24)), ensaio.prazoVotacaoEm());
    }

    @Test
    @DisplayName("FR-007: ensaio criado não tem remarcações no histórico")
    void criar_historicoDeRemarcacoesVazio() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        assertTrue(ensaio.historicoRemarcacoes().isEmpty());
    }

    @Test
    @DisplayName("data-model.md: dataHora e local informados são preservados, id é gerado e decisão final é PENDENTE")
    void criar_preservaDadosInformadosEGeraId() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        assertEquals("2026-09-25 19:00", ensaio.dataHora());
        assertEquals("Estúdio X", ensaio.local());
        assertNotNull(ensaio.id());
        assertFalse(ensaio.id().isBlank());
        assertEquals(Ensaio.DecisaoFinal.PENDENTE, ensaio.decisaoFinal());
    }

    @Test
    @DisplayName("data-model.md: local não informado (null) vira 'A definir'")
    void criar_localNuloViraADefinir() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", null, CRIADO_EM);

        assertEquals("A definir", ensaio.local());
    }

    @Test
    @DisplayName("T022: registrarVoto guarda o voto do integrante com o horário da resposta")
    void registrarVoto_guardaOVoto() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        Instant resposta = CRIADO_EM.plusSeconds(60);

        ensaio.registrarVoto("11999991111", Voto.Escolha.SIM, resposta);

        assertEquals(List.of(new Voto("11999991111", ensaio.id(), Voto.Escolha.SIM, resposta)), ensaio.votos());
    }

    @Test
    @DisplayName("T022: o segundo voto do mesmo integrante substitui o primeiro (resposta e horário)")
    void registrarVoto_repetido_substituiOAnterior() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
        Instant depois = CRIADO_EM.plusSeconds(120);

        ensaio.registrarVoto("11999991111", Voto.Escolha.SIM, CRIADO_EM.plusSeconds(60));
        ensaio.registrarVoto("11999991111", Voto.Escolha.NAO, depois);

        assertEquals(List.of(new Voto("11999991111", ensaio.id(), Voto.Escolha.NAO, depois)), ensaio.votos());
    }

    @Test
    @DisplayName("T022: votos de integrantes diferentes coexistem")
    void registrarVoto_integrantesDiferentes_coexistem() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        ensaio.registrarVoto("11999991111", Voto.Escolha.SIM, CRIADO_EM);
        ensaio.registrarVoto("11999992222", Voto.Escolha.NAO, CRIADO_EM);

        assertEquals(2, ensaio.votos().size());
    }

    private Ensaio carregarDoBanco(String id) {
        Instant agora = Instant.parse("2026-10-20T19:00:00Z");
        return Ensaio.reconstituir(
                id,
                TipoEnsaio.values()[0], // qualquer tipo serve aqui
                "terça 19h",
                "Estúdio",
                agora,
                agora.plusSeconds(24 * 3600),
                Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of());
    }

    @Test
    void doisObjetosComMesmoIdSaoIguais() {
        Ensaio a = carregarDoBanco("abc");
        Ensaio b = carregarDoBanco("abc");

        assertNotSame(a, b);
        assertEquals(a, b);
    }

    @Test
    void hashSetEncontraEnsaioCarregadoDeNovo() {
        Set<Ensaio> ensaios = new HashSet<>();
        ensaios.add(carregarDoBanco("abc"));

        Ensaio mesmoEnsaio = carregarDoBanco("abc");

        assertTrue(ensaios.contains(mesmoEnsaio), "o set deveria achar o ensaio");
    }

    @Test
    void hashSetNaoAceitaDuplicata() {
        Set<Ensaio> ensaios = new HashSet<>();
        ensaios.add(carregarDoBanco("abc"));
        ensaios.add(carregarDoBanco("abc"));
        assertEquals(1, ensaios.size(), "o set não deveria aceitar duplicatas");
    }

    private static Ensaio ensaioAberto() {
        return Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);
    }

    private static void votar(Ensaio ensaio, Voto.Escolha escolha, String... integrantes) {
        for (String integrante : integrantes) {
            ensaio.registrarVoto(integrante, escolha, CRIADO_EM.plus(Duration.ofHours(1)));
        }
    }

    @Test
    @DisplayName("FR-006: a votação encerra assim que o último elegível vota, antes das 24h")
    void ultimoElegivelVotou_encerraAVotacao() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");
        votar(ensaio, Voto.Escolha.NAO, "b");

        assertTrue(ensaio.encerrarSeTodosVotaram(Set.of("a", "b")));

        assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
    }

    @Test
    @DisplayName("FR-006: com algum elegível pendente, a votação continua aberta")
    void faltaUmElegivel_continuaAberta() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");

        assertFalse(ensaio.encerrarSeTodosVotaram(Set.of("a", "b")));

        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
    }

    @Test
    @DisplayName("FR-006: encerrar de novo uma votação já encerrada não conta como novo encerramento")
    void jaEncerrada_naoEncerraDeNovo() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");
        ensaio.encerrarSeTodosVotaram(Set.of("a"));

        assertFalse(ensaio.encerrarSeTodosVotaram(Set.of("a")));
    }

    @Test
    @DisplayName("FR-016: voto depois do encerramento é descartado, sem alterar votos nem reabrir")
    void votoAposEncerramento_ehDescartado() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");
        ensaio.encerrarSeTodosVotaram(Set.of("a"));

        assertFalse(ensaio.registrarVoto("a", Voto.Escolha.NAO, CRIADO_EM.plus(Duration.ofHours(2))));

        assertEquals(Voto.Escolha.SIM, ensaio.votos().get(0).escolha());
        assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
    }

    @Test
    @DisplayName("FR-010/FR-018: relatório conta sim, não e pendentes sobre os elegíveis")
    void gerarRelatorio_contaSobreOsElegiveis() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a", "b");
        votar(ensaio, Voto.Escolha.NAO, "c");

        RelatorioVotacao relatorio = ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a", "b", "c", "d"));

        assertEquals(ensaio.id(), relatorio.ensaioId());
        assertEquals(4, relatorio.totalIntegrantesElegiveis());
        assertEquals(2, relatorio.confirmados());
        assertEquals(1, relatorio.recusados());
        assertEquals(1, relatorio.naoRespondeu());
    }

    @Test
    @DisplayName("FR-018: voto de quem saiu do cadastro não entra nas contagens")
    void gerarRelatorio_ignoraVotoDeQuemSaiuDoCadastro() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a", "saiu");

        RelatorioVotacao relatorio = ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a", "b"));

        assertEquals(2, relatorio.totalIntegrantesElegiveis());
        assertEquals(1, relatorio.confirmados());
        assertEquals(1, relatorio.naoRespondeu());
    }

    @Test
    @DisplayName("FR-011: abaixo de 50% de sim, o relatório fica abaixo do quórum (3 de 8)")
    void gerarRelatorio_abaixoDe50PorCento() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a", "b", "c");
        votar(ensaio, Voto.Escolha.NAO, "d", "e", "f", "g", "h");

        assertTrue(ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a", "b", "c", "d", "e", "f", "g", "h"))
                .abaixoDoQuorum());
    }

    @Test
    @DisplayName("FR-012/Edge Case: exatamente 50% de sim atinge o quórum (4 de 8)")
    void gerarRelatorio_exatamente50PorCento() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a", "b", "c", "d");
        votar(ensaio, Voto.Escolha.NAO, "e", "f", "g", "h");

        assertFalse(ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a", "b", "c", "d", "e", "f", "g", "h"))
                .abaixoDoQuorum());
    }

    private static final Instant VINTE_E_TRES_HORAS = CRIADO_EM.plus(Duration.ofHours(23));
    private static final Instant VINTE_E_QUATRO_HORAS = CRIADO_EM.plus(Duration.ofHours(24));

    @Test
    @DisplayName("FR-008: com 23h de votação, quem está pendente recebe lembrete uma única vez")
    void lembrete_vinteETresHoras_soUmaVez() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");

        assertEquals(List.of("b"), ensaio.registrarLembrete(Set.of("a", "b"), VINTE_E_TRES_HORAS));
        assertEquals(
                List.of(), ensaio.registrarLembrete(Set.of("a", "b"), VINTE_E_TRES_HORAS.plus(Duration.ofMinutes(5))));
    }

    @Test
    @DisplayName("FR-008: antes de 23h não há lembrete, e ele continua disponível para depois")
    void lembrete_antesDeVinteETresHoras_naoEnvia() {
        Ensaio ensaio = ensaioAberto();

        assertEquals(List.of(), ensaio.registrarLembrete(Set.of("a"), VINTE_E_TRES_HORAS.minusSeconds(1)));
        assertEquals(List.of("a"), ensaio.registrarLembrete(Set.of("a"), VINTE_E_TRES_HORAS));
    }

    @Test
    @DisplayName("FR-008: lembrete já enviado continua valendo depois de reiniciar o bot")
    void lembrete_jaEnviado_sobreviveAReconstituir() {
        Ensaio ensaio = Ensaio.reconstituir(
                "id-1",
                TipoEnsaio.GERAL,
                "2026-09-25 19:00",
                "Estúdio X",
                CRIADO_EM,
                VINTE_E_QUATRO_HORAS,
                Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of(),
                VINTE_E_TRES_HORAS);

        assertEquals(List.of(), ensaio.registrarLembrete(Set.of("a"), VINTE_E_TRES_HORAS.plus(Duration.ofMinutes(5))));
        assertEquals(VINTE_E_TRES_HORAS, ensaio.lembreteEnviadoEm());
    }

    @Test
    @DisplayName("FR-008: com o prazo esgotado não se manda mais lembrete")
    void lembrete_prazoEsgotado_naoEnvia() {
        assertEquals(List.of(), ensaioAberto().registrarLembrete(Set.of("a"), VINTE_E_QUATRO_HORAS));
    }

    @Test
    @DisplayName("FR-007/FR-009: com 24h, encerra e cada pendente vira NAO_RESPONDEU, sem data de resposta")
    void prazo_vinteEQuatroHoras_encerraMarcandoPendentes() {
        Ensaio ensaio = ensaioAberto();

        assertTrue(ensaio.encerrarPorPrazo(Set.of("a"), VINTE_E_QUATRO_HORAS));

        assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
        Voto voto = ensaio.votos().get(0);
        assertEquals(Voto.Escolha.NAO_RESPONDEU, voto.escolha());
        assertNull(voto.respondidoEm());
    }

    @Test
    @DisplayName("FR-007: antes das 24h a votação não encerra por prazo")
    void prazo_antesDasVinteEQuatroHoras_naoEncerra() {
        Ensaio ensaio = ensaioAberto();

        assertFalse(ensaio.encerrarPorPrazo(Set.of("a"), VINTE_E_QUATRO_HORAS.minusSeconds(1)));

        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
        assertEquals(List.of(), ensaio.votos());
    }

    @Test
    @DisplayName("FR-007: votação já encerrada não encerra por prazo de novo")
    void prazo_jaEncerrada_naoEncerraDeNovo() {
        Ensaio ensaio = ensaioAberto();
        ensaio.encerrarPorPrazo(Set.of("a"), VINTE_E_QUATRO_HORAS);

        assertFalse(ensaio.encerrarPorPrazo(Set.of("a"), VINTE_E_QUATRO_HORAS.plusSeconds(1)));
    }

    @Test
    @DisplayName("US3 cenário 3: quem respondeu depois do lembrete mantém a resposta, sem a tag")
    void prazo_respondeuDepoisDoLembrete_mantemResposta() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarLembrete(Set.of("a", "b"), VINTE_E_TRES_HORAS);
        ensaio.registrarVoto("a", Voto.Escolha.NAO, VINTE_E_TRES_HORAS.plus(Duration.ofMinutes(10)));

        ensaio.encerrarPorPrazo(Set.of("a", "b"), VINTE_E_QUATRO_HORAS);

        RelatorioVotacao relatorio = ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a", "b"));
        assertEquals(1, relatorio.recusados());
        assertEquals(1, relatorio.naoRespondeu());
    }

    private static final Instant REMARCADO_EM = CRIADO_EM.plus(Duration.ofHours(2));

    @Test
    @DisplayName("FR-013/FR-014/FR-017: remarcar com votação aberta zera os votos, troca a data e reconta o prazo")
    void remarcar_votacaoAberta_reiniciaARodada() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");

        ensaio.remarcar("08/11/2026 19:00", REMARCADO_EM);

        assertEquals("08/11/2026 19:00", ensaio.dataHora());
        assertEquals(List.of(), ensaio.votos());
        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
        assertEquals(REMARCADO_EM.plus(Duration.ofHours(24)), ensaio.prazoVotacaoEm());
        assertEquals(List.of(new Ensaio.Remarcacao("08/11/2026 19:00", REMARCADO_EM)), ensaio.historicoRemarcacoes());
    }

    @Test
    @DisplayName("FR-013/US4 cenário 2: remarcar reabre uma votação já encerrada")
    void remarcar_votacaoEncerrada_reabre() {
        Ensaio ensaio = ensaioAberto();
        votar(ensaio, Voto.Escolha.SIM, "a");
        ensaio.encerrarSeTodosVotaram(Set.of("a"));

        ensaio.remarcar("08/11/2026 19:00", REMARCADO_EM);

        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
        assertEquals(List.of(), ensaio.votos());
        assertTrue(ensaio.registrarVoto("a", Voto.Escolha.NAO, REMARCADO_EM.plusSeconds(60)));
    }

    @Test
    @DisplayName("Edge Case: duas remarcações seguidas, vale a mais recente e o prazo reconta a partir dela")
    void remarcar_duasVezes_valeAMaisRecente() {
        Ensaio ensaio = ensaioAberto();
        Instant segunda = REMARCADO_EM.plus(Duration.ofHours(1));

        ensaio.remarcar("08/11/2026 19:00", REMARCADO_EM);
        ensaio.remarcar("09/11/2026 20:00", segunda);

        assertEquals("09/11/2026 20:00", ensaio.dataHora());
        assertEquals(segunda.plus(Duration.ofHours(24)), ensaio.prazoVotacaoEm());
        assertEquals(2, ensaio.historicoRemarcacoes().size());
    }

    @Test
    @DisplayName("FR-008/FR-017: a nova rodada tem direito a um novo lembrete")
    void remarcar_liberaNovoLembrete() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarLembrete(Set.of("a"), VINTE_E_TRES_HORAS);

        ensaio.remarcar("08/11/2026 19:00", VINTE_E_TRES_HORAS.plusSeconds(60));

        assertNull(ensaio.lembreteEnviadoEm());
        assertEquals(
                List.of("a"),
                ensaio.registrarLembrete(
                        Set.of("a"), VINTE_E_TRES_HORAS.plusSeconds(60).plus(Duration.ofHours(23))));
    }

    // ---- T004: inicioEm, lembretes 24h/2h, presenças ----

    private static final Instant INICIO_20_12 = java.time.ZonedDateTime.of(
                    2026, 12, 20, 19, 0, 0, 0, java.time.ZoneId.of("America/Sao_Paulo"))
            .toInstant();

    private static Ensaio.Reconstituicao reconstituicaoBase(String dataHora) {
        return Ensaio.reconstituicao(
                "id-1",
                TipoEnsaio.GERAL,
                dataHora,
                "Estúdio X",
                CRIADO_EM,
                CRIADO_EM.plus(Duration.ofHours(24)),
                Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE);
    }

    @Test
    @DisplayName("T004: criar calcula inicioEm a partir da dataHora, no fuso de São Paulo")
    void criar_preencheInicioEm() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "20/12/2026 19:00", "Estúdio X", CRIADO_EM);

        assertEquals(INICIO_20_12, ensaio.inicioEm());
        assertNull(ensaio.encerradoEm());
        assertNull(ensaio.lembrete24hEnviadoEm());
        assertNull(ensaio.lembrete2hEnviadoEm());
        assertTrue(ensaio.presencas().isEmpty());
    }

    @Test
    @DisplayName("T004: criar com data que não dá para entender lança DataHoraInvalidaException")
    void criar_dataInvalida_lancaExcecao() {
        assertThrows(
                DataHoraInvalidaException.class,
                () -> Ensaio.criar(TipoEnsaio.GERAL, "amanhã", "Estúdio X", CRIADO_EM));
    }

    @Test
    @DisplayName("T004: remarcar recalcula inicioEm")
    void remarcar_recalculaInicioEm() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-12-20 19:00", "Estúdio X", CRIADO_EM);

        ensaio.remarcar("21/12/2026 20:30", REMARCADO_EM);

        assertEquals(
                java.time.ZonedDateTime.of(2026, 12, 21, 20, 30, 0, 0, java.time.ZoneId.of("America/Sao_Paulo"))
                        .toInstant(),
                ensaio.inicioEm());
    }

    @Test
    @DisplayName("T004: remarcar zera os lembretes de 24h e de 2h")
    void remarcar_zeraLembretes24hE2h() {
        Ensaio ensaio = reconstituicaoBase("20/12/2026 19:00")
                .inicioEm(INICIO_20_12)
                .lembrete24hEnviadoEm(INICIO_20_12.minus(Duration.ofHours(24)))
                .lembrete2hEnviadoEm(INICIO_20_12.minus(Duration.ofHours(2)))
                .build();

        ensaio.remarcar("21/12/2026 20:30", REMARCADO_EM);

        assertNull(ensaio.lembrete24hEnviadoEm());
        assertNull(ensaio.lembrete2hEnviadoEm());
    }

    @Test
    @DisplayName("T004: remarcar com data inválida lança exceção e deixa o ensaio como estava")
    void remarcar_dataInvalida_naoAlteraOEnsaio() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "20/12/2026 19:00", "Estúdio X", CRIADO_EM);
        votar(ensaio, Voto.Escolha.SIM, "a");

        assertThrows(DataHoraInvalidaException.class, () -> ensaio.remarcar("amanhã", REMARCADO_EM));

        assertEquals("20/12/2026 19:00", ensaio.dataHora());
        assertEquals(INICIO_20_12, ensaio.inicioEm());
        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
        assertEquals(1, ensaio.votos().size());
        assertEquals(CRIADO_EM.plus(Duration.ofHours(24)), ensaio.prazoVotacaoEm());
        assertTrue(ensaio.historicoRemarcacoes().isEmpty());
    }

    @Test
    @DisplayName("T004: reconstituicao sem inicioEm (linha antiga) não valida a data e deixa inicioEm nulo")
    void reconstituicao_semInicioEm_naoValida() {
        Ensaio ensaio = reconstituicaoBase("terça 19h").build();

        assertEquals("terça 19h", ensaio.dataHora());
        assertNull(ensaio.inicioEm());
        assertNull(ensaio.encerradoEm());
        assertNull(ensaio.lembrete24hEnviadoEm());
        assertNull(ensaio.lembrete2hEnviadoEm());
        assertTrue(ensaio.presencas().isEmpty());
    }

    @Test
    @DisplayName("T004: reconstituicao devolve nos getters tudo o que foi informado")
    void reconstituicao_preservaOsCamposInformados() {
        Instant encerrado = INICIO_20_12.plus(Duration.ofHours(2));
        Instant lembrete24 = INICIO_20_12.minus(Duration.ofHours(24));
        Instant lembrete2 = INICIO_20_12.minus(Duration.ofHours(2));
        Instant lembreteVotacao = CRIADO_EM.plus(Duration.ofHours(23));
        Voto voto = new Voto("a", "id-1", Voto.Escolha.SIM, CRIADO_EM);
        Presenca presenca = new Presenca("a", INICIO_20_12.plusSeconds(60));
        Ensaio.Remarcacao remarcacao = new Ensaio.Remarcacao("20/12/2026 19:00", CRIADO_EM);

        Ensaio ensaio = Ensaio.reconstituicao(
                        "id-1",
                        TipoEnsaio.VOCAL,
                        "20/12/2026 19:00",
                        "Estúdio X",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.REALIZADO)
                .historicoRemarcacoes(List.of(remarcacao))
                .votos(List.of(voto))
                .lembreteEnviadoEm(lembreteVotacao)
                .inicioEm(INICIO_20_12)
                .encerradoEm(encerrado)
                .lembrete24hEnviadoEm(lembrete24)
                .lembrete2hEnviadoEm(lembrete2)
                .presencas(List.of(presenca))
                .build();

        assertEquals("id-1", ensaio.id());
        assertEquals(TipoEnsaio.VOCAL, ensaio.tipo());
        assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
        assertEquals(Ensaio.DecisaoFinal.REALIZADO, ensaio.decisaoFinal());
        assertEquals(List.of(remarcacao), ensaio.historicoRemarcacoes());
        assertEquals(List.of(voto), ensaio.votos());
        assertEquals(lembreteVotacao, ensaio.lembreteEnviadoEm());
        assertEquals(INICIO_20_12, ensaio.inicioEm());
        assertEquals(encerrado, ensaio.encerradoEm());
        assertEquals(lembrete24, ensaio.lembrete24hEnviadoEm());
        assertEquals(lembrete2, ensaio.lembrete2hEnviadoEm());
        assertEquals(List.of(presenca), ensaio.presencas());
    }

    // ---- T015: decisão final do ensaio (FR-004, FR-005) ----

    private static Ensaio ensaioCom(Ensaio.Status status, Ensaio.DecisaoFinal decisao) {
        return Ensaio.reconstituicao(
                        "id-dec",
                        TipoEnsaio.VOCAL,
                        "08/11/2026 19:00",
                        "igreja",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        status,
                        decisao)
                .build();
    }

    private static RelatorioVotacao relatorio(int confirmados, int total, boolean abaixoDoQuorum) {
        return new RelatorioVotacao("id-dec", total, confirmados, total - confirmados, 0, abaixoDoQuorum);
    }

    @Test
    @DisplayName("FR-004/T015: com 50% ou mais de sim, confirmarSeAtingiuQuorum confirma o ensaio pendente")
    void confirmarSeAtingiuQuorum_noQuorum_confirma() {
        Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, Ensaio.DecisaoFinal.PENDENTE);

        assertTrue(ensaio.confirmarSeAtingiuQuorum(relatorio(1, 2, false)));

        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, ensaio.decisaoFinal());
    }

    @Test
    @DisplayName("FR-004/T015: abaixo de 50%, confirmarSeAtingiuQuorum não muda nada e o ensaio segue pendente")
    void confirmarSeAtingiuQuorum_abaixoDoQuorum_continuaPendente() {
        Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, Ensaio.DecisaoFinal.PENDENTE);

        assertFalse(ensaio.confirmarSeAtingiuQuorum(relatorio(0, 2, true)));

        assertEquals(Ensaio.DecisaoFinal.PENDENTE, ensaio.decisaoFinal());
    }

    @Test
    @DisplayName("FR-004/T015: confirmarSeAtingiuQuorum não mexe em ensaio já CONFIRMADO, CANCELADO ou REALIZADO")
    void confirmarSeAtingiuQuorum_decisaoJaTomada_naoMuda() {
        for (Ensaio.DecisaoFinal decisao :
                List.of(Ensaio.DecisaoFinal.CONFIRMADO, Ensaio.DecisaoFinal.CANCELADO, Ensaio.DecisaoFinal.REALIZADO)) {
            Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, decisao);

            assertFalse(ensaio.confirmarSeAtingiuQuorum(relatorio(2, 2, false)), decisao.name());

            assertEquals(decisao, ensaio.decisaoFinal());
        }
    }

    @Test
    @DisplayName("FR-005/T015: decidir(true) confirma o ensaio pendente e devolve true")
    void decidir_vaiTer_confirma() {
        Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, Ensaio.DecisaoFinal.PENDENTE);

        assertTrue(ensaio.decidir(true));

        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, ensaio.decisaoFinal());
    }

    @Test
    @DisplayName("FR-005/T015: decidir(false) cancela o ensaio pendente e fecha a votação")
    void decidir_naoVaiTer_cancelaEFechaAVotacao() {
        Ensaio ensaio = ensaioCom(Ensaio.Status.VOTACAO_ABERTA, Ensaio.DecisaoFinal.PENDENTE);

        assertTrue(ensaio.decidir(false));

        assertEquals(Ensaio.DecisaoFinal.CANCELADO, ensaio.decisaoFinal());
        assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
    }

    @Test
    @DisplayName("FR-005/T015: decidir sobre ensaio CANCELADO ou REALIZADO não muda nada e devolve false")
    void decidir_ensaioFinal_naoMudaNada() {
        for (Ensaio.DecisaoFinal decisao : List.of(Ensaio.DecisaoFinal.CANCELADO, Ensaio.DecisaoFinal.REALIZADO)) {
            for (boolean vaiTer : new boolean[] {true, false}) {
                Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, decisao);

                assertFalse(ensaio.decidir(vaiTer), decisao + " vaiTer=" + vaiTer);

                assertEquals(decisao, ensaio.decisaoFinal());
                assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
            }
        }
    }

    @Test
    @DisplayName("FR-004/T015: em ensaio CONFIRMADO, decidir(true) não muda nada e devolve false")
    void decidir_confirmadoComVaiTer_naoMuda() {
        Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, Ensaio.DecisaoFinal.CONFIRMADO);

        assertFalse(ensaio.decidir(true));

        assertEquals(Ensaio.DecisaoFinal.CONFIRMADO, ensaio.decisaoFinal());
    }

    @Test
    @DisplayName("FR-004/T015: a líder pode cancelar um ensaio já CONFIRMADO com decidir(false)")
    void decidir_confirmadoComNaoVaiTer_cancela() {
        Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, Ensaio.DecisaoFinal.CONFIRMADO);

        assertTrue(ensaio.decidir(false));

        assertEquals(Ensaio.DecisaoFinal.CANCELADO, ensaio.decisaoFinal());
        assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
    }

    @Test
    @DisplayName("FR-004/T015: cancelar muda PENDENTE ou CONFIRMADO para CANCELADO e fecha a votação")
    void cancelar_pendenteOuConfirmado_cancelaEFechaAVotacao() {
        for (Ensaio.DecisaoFinal decisao : List.of(Ensaio.DecisaoFinal.PENDENTE, Ensaio.DecisaoFinal.CONFIRMADO)) {
            Ensaio ensaio = ensaioCom(Ensaio.Status.VOTACAO_ABERTA, decisao);

            assertTrue(ensaio.cancelar(), decisao.name());

            assertEquals(Ensaio.DecisaoFinal.CANCELADO, ensaio.decisaoFinal());
            assertEquals(Ensaio.Status.ENCERRADA, ensaio.status());
        }
    }

    @Test
    @DisplayName("FR-004/T015: cancelar sobre ensaio CANCELADO ou REALIZADO não muda nada e devolve false")
    void cancelar_ensaioFinal_naoMudaNada() {
        for (Ensaio.DecisaoFinal decisao : List.of(Ensaio.DecisaoFinal.CANCELADO, Ensaio.DecisaoFinal.REALIZADO)) {
            Ensaio ensaio = ensaioCom(Ensaio.Status.ENCERRADA, decisao);

            assertFalse(ensaio.cancelar(), decisao.name());

            assertEquals(decisao, ensaio.decisaoFinal());
        }
    }

    private static final Instant RESPOSTA = CRIADO_EM.plus(Duration.ofHours(1));

    @Test
    @DisplayName("T027/FR-007: NAO com motivo grava o motivo e não fica aguardando")
    void registrarVoto_naoComMotivo_gravaOMotivo() {
        Ensaio ensaio = ensaioAberto();

        assertTrue(ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, "vou trabalhar"));

        assertEquals(
                List.of(new Voto("a", ensaio.id(), Voto.Escolha.NAO, RESPOSTA, "vou trabalhar", false)),
                ensaio.votos());
    }

    @Test
    @DisplayName("T027/FR-007: o motivo do NAO é gravado sem espaços nas pontas")
    void registrarVoto_naoComMotivo_removeEspacosDasPontas() {
        Ensaio ensaio = ensaioAberto();

        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, "  vou trabalhar  ");

        assertEquals("vou trabalhar", ensaio.votos().get(0).motivo());
    }

    @Test
    @DisplayName("T027/FR-009: NAO sem motivo (null) fica aguardando o motivo")
    void registrarVoto_naoSemMotivo_ficaAguardando() {
        Ensaio ensaio = ensaioAberto();

        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, null);

        assertEquals(List.of(new Voto("a", ensaio.id(), Voto.Escolha.NAO, RESPOSTA, null, true)), ensaio.votos());
    }

    @Test
    @DisplayName("T027/FR-009: NAO com motivo em branco também fica aguardando o motivo")
    void registrarVoto_naoComMotivoEmBranco_ficaAguardando() {
        Ensaio ensaio = ensaioAberto();

        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, "   ");

        assertEquals(List.of(new Voto("a", ensaio.id(), Voto.Escolha.NAO, RESPOSTA, null, true)), ensaio.votos());
    }

    @Test
    @DisplayName("T027: o registrarVoto de 3 argumentos (spec-001) mantém o comportamento antigo e não pede motivo")
    void registrarVoto_tresArgumentos_naoFicaAguardando() {
        Ensaio ensaio = ensaioAberto();

        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA);

        assertFalse(ensaio.votos().get(0).aguardandoMotivo());
    }

    @Test
    @DisplayName("T027/FR-007: SIM nunca fica aguardando motivo, nem quando um motivo é informado")
    void registrarVoto_sim_nuncaFicaAguardando() {
        Ensaio ensaio = ensaioAberto();

        ensaio.registrarVoto("a", Voto.Escolha.SIM, RESPOSTA, null);
        ensaio.registrarVoto("b", Voto.Escolha.SIM, RESPOSTA, "vou trabalhar");

        assertEquals(
                new Voto("a", ensaio.id(), Voto.Escolha.SIM, RESPOSTA, null, false),
                ensaio.votos().get(0));
        assertEquals(
                new Voto("b", ensaio.id(), Voto.Escolha.SIM, RESPOSTA, null, false),
                ensaio.votos().get(1));
    }

    @Test
    @DisplayName("T027/FR-009: registrarMotivo grava o motivo, limpa a marca e mantém escolha e horário")
    void registrarMotivo_gravaELimpaAMarca() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, null);

        assertTrue(ensaio.registrarMotivo("a", " vou viajar "));

        assertEquals(
                List.of(new Voto("a", ensaio.id(), Voto.Escolha.NAO, RESPOSTA, "vou viajar", false)), ensaio.votos());
    }

    @Test
    @DisplayName("T027/FR-016: com a votação encerrada, registrarMotivo devolve false e não altera o voto")
    void registrarMotivo_votacaoEncerrada_devolveFalse() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, null);
        ensaio.encerrarSeTodosVotaram(Set.of("a"));

        assertFalse(ensaio.registrarMotivo("a", "vou viajar"));

        assertNull(ensaio.votos().get(0).motivo());
        assertTrue(ensaio.votos().get(0).aguardandoMotivo());
    }

    @Test
    @DisplayName("T027/FR-009: registrarMotivo sem voto do integrante devolve false")
    void registrarMotivo_semVoto_devolveFalse() {
        Ensaio ensaio = ensaioAberto();

        assertFalse(ensaio.registrarMotivo("a", "vou viajar"));

        assertTrue(ensaio.votos().isEmpty());
    }

    @Test
    @DisplayName("T027/FR-009: registrarMotivo com voto que não está aguardando devolve false e não muda o motivo")
    void registrarMotivo_votoNaoAguardando_devolveFalse() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, "vou trabalhar");
        ensaio.registrarVoto("b", Voto.Escolha.SIM, RESPOSTA, null);

        assertFalse(ensaio.registrarMotivo("a", "outro motivo"));
        assertFalse(ensaio.registrarMotivo("b", "outro motivo"));

        assertEquals("vou trabalhar", ensaio.votos().get(0).motivo());
        assertNull(ensaio.votos().get(1).motivo());
    }

    @Test
    @DisplayName("T027/FR-007: o relatório traz o motivo de cada NAO de elegível (null quando não informou)")
    void gerarRelatorio_trazOsMotivosDoNao() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarVoto("a", Voto.Escolha.NAO, RESPOSTA, "vou trabalhar");
        ensaio.registrarVoto("b", Voto.Escolha.NAO, RESPOSTA, null);
        ensaio.registrarVoto("c", Voto.Escolha.SIM, RESPOSTA, null);

        RelatorioVotacao relatorio = ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a", "b", "c", "d"));

        assertEquals(2, relatorio.motivosDoNao().size());
        assertTrue(relatorio.motivosDoNao().contains(new MotivoDoNao("a", "vou trabalhar")));
        assertTrue(relatorio.motivosDoNao().contains(new MotivoDoNao("b", null)));
    }

    @Test
    @DisplayName("T027/FR-018: o NAO de quem saiu do cadastro não entra nos motivos do relatório")
    void gerarRelatorio_motivosIgnoramQuemSaiuDoCadastro() {
        Ensaio ensaio = ensaioAberto();
        ensaio.registrarVoto("saiu", Voto.Escolha.NAO, RESPOSTA, "vou trabalhar");

        RelatorioVotacao relatorio = ensaio.gerarRelatorio(new RegraDeQuorum(), Set.of("a"));

        assertTrue(relatorio.motivosDoNao().isEmpty());
    }

    // ---- T037: chegada (FR-012 a FR-015) ----

    private static final String CHEGOU = "a";
    private static final Duration ANTES_DA_JANELA = Duration.ofMinutes(30);
    private static final Duration DURACAO_DA_JANELA = Duration.ofHours(3);

    private static Ensaio ensaioConfirmadoComSim(String... quemVotouSim) {
        return ensaioConfirmadoCom(java.util.Arrays.stream(quemVotouSim)
                .map(integrante -> votoDe(integrante, Voto.Escolha.SIM))
                .toArray(Voto[]::new));
    }

    private static Voto votoDe(String integrante, Voto.Escolha escolha) {
        return new Voto(integrante, "id-chegada", escolha, CRIADO_EM);
    }

    private static Ensaio ensaioConfirmadoCom(Voto... votos) {
        return Ensaio.reconstituicao(
                        "id-chegada",
                        TipoEnsaio.VOCAL,
                        "20/12/2026 19:00",
                        "Estúdio X",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        Ensaio.DecisaoFinal.CONFIRMADO)
                .inicioEm(INICIO_20_12)
                .votos(List.of(votos))
                .build();
    }

    private static Ensaio ensaioComDecisao(
            Ensaio.DecisaoFinal decisao, @org.jspecify.annotations.Nullable Instant inicio) {
        return Ensaio.reconstituicao(
                        "id-chegada",
                        TipoEnsaio.VOCAL,
                        "20/12/2026 19:00",
                        "Estúdio X",
                        CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(24)),
                        Ensaio.Status.ENCERRADA,
                        decisao)
                .inicioEm(inicio)
                .votos(List.of(new Voto(CHEGOU, "id-chegada", Voto.Escolha.SIM, CRIADO_EM)))
                .build();
    }

    @ParameterizedTest(name = "{0} s em relação ao início: janela aberta = {1}")
    @CsvSource({"-1801, false", "-1800, true", "-1, true", "0, true", "10799, true", "10800, false", "10801, false"})
    @DisplayName("T037/FR-013: a janela de chegada vai de inicioEm − 30 min (inclusive) até inicioEm + 3h (exclusive)")
    void janelaDeChegadaAberta_limites(long segundosEmRelacaoAoInicio, boolean esperado) {
        Ensaio ensaio = ensaioConfirmadoComSim(CHEGOU);

        assertEquals(esperado, ensaio.janelaDeChegadaAberta(INICIO_20_12.plusSeconds(segundosEmRelacaoAoInicio)));
    }

    @ParameterizedTest(name = "decisão {0}")
    @EnumSource(
            value = Ensaio.DecisaoFinal.class,
            names = {"PENDENTE", "CANCELADO", "REALIZADO"})
    @DisplayName("T037/FR-012: só ensaio CONFIRMADO tem janela de chegada aberta")
    void janelaDeChegadaAberta_decisaoNaoConfirmada_fechada(Ensaio.DecisaoFinal decisao) {
        assertFalse(ensaioComDecisao(decisao, INICIO_20_12).janelaDeChegadaAberta(INICIO_20_12));
    }

    @Test
    @DisplayName("T037: ensaio sem inicioEm (texto livre antigo) nunca tem janela de chegada aberta")
    void janelaDeChegadaAberta_semInicioEm_fechada() {
        assertFalse(ensaioComDecisao(Ensaio.DecisaoFinal.CONFIRMADO, null).janelaDeChegadaAberta(INICIO_20_12));
    }

    @ParameterizedTest(name = "{0} s em relação ao início")
    @CsvSource({"-1800", "-600", "0", "3600", "10799"})
    @DisplayName(
            "T037/FR-012: quem votou SIM e chega dentro da janela (limites inclusive) tem a chegada REGISTRADA e gravada")
    void registrarChegada_dentroDaJanela_registra(long segundosEmRelacaoAoInicio) {
        Ensaio ensaio = ensaioConfirmadoComSim(CHEGOU);
        Instant agora = INICIO_20_12.plusSeconds(segundosEmRelacaoAoInicio);

        assertEquals(ResultadoChegada.REGISTRADA, ensaio.registrarChegada(CHEGOU, agora));

        assertEquals(List.of(new Presenca(CHEGOU, agora)), ensaio.presencas());
        assertEquals(Optional.of(new Presenca(CHEGOU, agora)), ensaio.presencaDe(CHEGOU));
    }

    @ParameterizedTest(name = "{0} s em relação ao início")
    @CsvSource({"-1801", "10800"})
    @DisplayName("T037/FR-014: 1 s antes de −30 min e exatamente em +3h dá FORA_DA_JANELA e não grava nada")
    void registrarChegada_foraDaJanela_naoRegistra(long segundosEmRelacaoAoInicio) {
        Ensaio ensaio = ensaioConfirmadoComSim(CHEGOU);

        assertEquals(
                ResultadoChegada.FORA_DA_JANELA,
                ensaio.registrarChegada(CHEGOU, INICIO_20_12.plusSeconds(segundosEmRelacaoAoInicio)));

        assertTrue(ensaio.presencas().isEmpty());
    }

    @ParameterizedTest(name = "decisão {0}")
    @EnumSource(
            value = Ensaio.DecisaoFinal.class,
            names = {"PENDENTE", "CANCELADO", "REALIZADO"})
    @DisplayName("T037/FR-014: ensaio PENDENTE, CANCELADO ou REALIZADO dá FORA_DA_JANELA, mesmo no horário marcado")
    void registrarChegada_ensaioNaoConfirmado_foraDaJanela(Ensaio.DecisaoFinal decisao) {
        Ensaio ensaio = ensaioComDecisao(decisao, INICIO_20_12);

        assertEquals(ResultadoChegada.FORA_DA_JANELA, ensaio.registrarChegada(CHEGOU, INICIO_20_12));

        assertTrue(ensaio.presencas().isEmpty());
    }

    @Test
    @DisplayName("T037/FR-014: ensaio CONFIRMADO sem inicioEm dá FORA_DA_JANELA")
    void registrarChegada_semInicioEm_foraDaJanela() {
        Ensaio ensaio = ensaioComDecisao(Ensaio.DecisaoFinal.CONFIRMADO, null);

        assertEquals(ResultadoChegada.FORA_DA_JANELA, ensaio.registrarChegada(CHEGOU, INICIO_20_12));

        assertTrue(ensaio.presencas().isEmpty());
    }

    @ParameterizedTest(name = "voto {0}")
    @EnumSource(
            value = Voto.Escolha.class,
            names = {"NAO", "NAO_RESPONDEU"})
    @DisplayName("T037/FR-012: quem votou NAO ou NAO_RESPONDEU dá NAO_CONFIRMOU e não grava presença")
    void registrarChegada_votoNaoSim_naoConfirmou(Voto.Escolha escolha) {
        Ensaio ensaio = ensaioConfirmadoCom(votoDe(CHEGOU, escolha));

        assertEquals(ResultadoChegada.NAO_CONFIRMOU, ensaio.registrarChegada(CHEGOU, INICIO_20_12));

        assertTrue(ensaio.presencas().isEmpty());
    }

    @Test
    @DisplayName("T037/FR-012: quem não tem voto nenhum dá NAO_CONFIRMOU e não grava presença")
    void registrarChegada_semVoto_naoConfirmou() {
        Ensaio ensaio = ensaioConfirmadoComSim("outro");

        assertEquals(ResultadoChegada.NAO_CONFIRMOU, ensaio.registrarChegada(CHEGOU, INICIO_20_12));

        assertTrue(ensaio.presencas().isEmpty());
    }

    @Test
    @DisplayName("T037/FR-015: a segunda chegada dá JA_REGISTRADA e mantém o primeiro horário")
    void registrarChegada_repetida_mantemOPrimeiroHorario() {
        Ensaio ensaio = ensaioConfirmadoComSim(CHEGOU);
        Instant primeira = INICIO_20_12.minusSeconds(300);

        ensaio.registrarChegada(CHEGOU, primeira);
        ResultadoChegada segunda = ensaio.registrarChegada(CHEGOU, INICIO_20_12.plusSeconds(600));

        assertEquals(ResultadoChegada.JA_REGISTRADA, segunda);
        assertEquals(List.of(new Presenca(CHEGOU, primeira)), ensaio.presencas());
    }

    @Test
    @DisplayName("T037/FR-014: fora da janela vale mais do que não ter confirmado")
    void registrarChegada_foraDaJanelaEQuemNaoConfirmou_foraDaJanela() {
        Ensaio ensaio = ensaioConfirmadoComSim("outro");

        assertEquals(
                ResultadoChegada.FORA_DA_JANELA,
                ensaio.registrarChegada(
                        CHEGOU, INICIO_20_12.minus(ANTES_DA_JANELA).minusSeconds(1)));
    }

    @Test
    @DisplayName("T037/FR-015: fora da janela vale mais do que já ter chegada registrada")
    void registrarChegada_foraDaJanelaComPresenca_foraDaJanela() {
        Ensaio ensaio = ensaioConfirmadoComSim(CHEGOU);
        ensaio.registrarChegada(CHEGOU, INICIO_20_12);

        assertEquals(
                ResultadoChegada.FORA_DA_JANELA, ensaio.registrarChegada(CHEGOU, INICIO_20_12.plus(DURACAO_DA_JANELA)));
    }

    @Test
    @DisplayName("T037: votouSim é verdadeiro só para quem votou SIM")
    void votouSim_soParaQuemVotouSim() {
        Ensaio ensaio = ensaioConfirmadoCom(votoDe(CHEGOU, Voto.Escolha.SIM), votoDe("b", Voto.Escolha.NAO));

        assertTrue(ensaio.votouSim(CHEGOU));
        assertFalse(ensaio.votouSim("b"));
        assertFalse(ensaio.votouSim("c"));
    }

    @Test
    @DisplayName("T037: presencaDe é vazio para quem ainda não chegou")
    void presencaDe_semChegada_vazio() {
        assertEquals(Optional.empty(), ensaioConfirmadoComSim(CHEGOU).presencaDe(CHEGOU));
    }

    @Test
    @DisplayName("T037/FR-013: remarcar limpa as presenças, porque a janela passa a valer para a nova data")
    void remarcar_limpaAsPresencas() {
        Ensaio ensaio = ensaioConfirmadoComSim(CHEGOU);
        ensaio.registrarChegada(CHEGOU, INICIO_20_12);

        ensaio.remarcar("21/12/2026 20:30", REMARCADO_EM);

        assertTrue(ensaio.presencas().isEmpty());
        assertEquals(Optional.empty(), ensaio.presencaDe(CHEGOU));
    }
}
