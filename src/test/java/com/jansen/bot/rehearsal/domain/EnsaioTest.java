package com.jansen.bot.rehearsal.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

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
        Ensaio ensaio = Ensaio.reconstituir("id-1", TipoEnsaio.VOCAL, "2026-09-25 19:00", "Estúdio X",
                CRIADO_EM, CRIADO_EM.plus(Duration.ofHours(12)), Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE, List.of(), List.of());

        assertEquals(TipoEnsaio.VOCAL, ensaio.tipo());
    }

    @Test
    @DisplayName("FR-019: o tipo é obrigatório, criar e reconstituir rejeitam tipo nulo")
    void tipoNulo_ehRejeitado() {
        assertThrows(NullPointerException.class,
                () -> Ensaio.criar(null, "2026-09-25 19:00", "Estúdio X", CRIADO_EM));
        assertThrows(NullPointerException.class,
                () -> Ensaio.reconstituir("id-1", null, "2026-09-25 19:00", "Estúdio X", CRIADO_EM,
                        CRIADO_EM.plus(Duration.ofHours(12)), Ensaio.Status.VOTACAO_ABERTA,
                        Ensaio.DecisaoFinal.PENDENTE, List.of(), List.of()));
    }

    @Test
    @DisplayName("FR-019: TipoEnsaio tem exatamente VOCAL, INSTRUMENTAL e GERAL")
    void tipoEnsaio_valores() {
        assertEquals(List.of("VOCAL", "INSTRUMENTAL", "GERAL"),
                java.util.Arrays.stream(TipoEnsaio.values()).map(Enum::name).toList());
    }

    @Test
    @DisplayName("FR-007: ensaio criado nasce com votação aberta")
    void criar_nasceComVotacaoAberta() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        assertEquals(Ensaio.Status.VOTACAO_ABERTA, ensaio.status());
    }

    @Test
    @DisplayName("FR-007: prazo de votação é criadoEm + 12h")
    void criar_prazoDeVotacaoEhCriadoEmMais12Horas() {
        Ensaio ensaio = Ensaio.criar(TipoEnsaio.GERAL, "2026-09-25 19:00", "Estúdio X", CRIADO_EM);

        assertEquals(CRIADO_EM, ensaio.criadoEm());
        assertEquals(CRIADO_EM.plus(Duration.ofHours(12)), ensaio.prazoVotacaoEm());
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
                TipoEnsaio.values()[0],   // qualquer tipo serve aqui
                "terça 19h",
                "Estúdio",
                agora,
                agora.plusSeconds(12 * 3600),
                Ensaio.Status.VOTACAO_ABERTA,
                Ensaio.DecisaoFinal.PENDENTE,
                List.of(),
                List.of()
        );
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
}
