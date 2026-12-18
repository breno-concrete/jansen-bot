package com.jansen.bot.rehearsal.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jansen.bot.exception.DataHoraInvalidaException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DataHoraDoEnsaioTest {

    private static final Instant ESPERADO = ZonedDateTime.of(2026, 12, 20, 19, 0, 0, 0, ZoneId.of("America/Sao_Paulo"))
            .toInstant();

    @Test
    @DisplayName("T003: dd/MM/yyyy HH:mm é interpretado no fuso de São Paulo")
    void de_formatoBrasileiro_usaFusoDeSaoPaulo() {
        assertEquals(ESPERADO, DataHoraDoEnsaio.de("20/12/2026 19:00").instante());
    }

    @Test
    @DisplayName("T003: yyyy-MM-dd HH:mm é interpretado no fuso de São Paulo")
    void de_formatoIso_usaFusoDeSaoPaulo() {
        assertEquals(ESPERADO, DataHoraDoEnsaio.de("2026-12-20 19:00").instante());
    }

    @Test
    @DisplayName("T003: espaços nas pontas são removidos")
    void de_aparaEspacosDasPontas() {
        assertEquals(ESPERADO, DataHoraDoEnsaio.de("  20/12/2026 19:00  ").instante());
    }

    @Test
    @DisplayName("T003: texto() guarda o texto original (sem os espaços das pontas)")
    void texto_guardaOTextoOriginal() {
        assertEquals(
                "20/12/2026 19:00", DataHoraDoEnsaio.de("  20/12/2026 19:00 ").texto());
        assertEquals("2026-12-20 19:00", DataHoraDoEnsaio.de("2026-12-20 19:00").texto());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "20/12 19h", "amanhã", "31/02/2026 19:00", "20/12/2026"})
    @DisplayName("T003: texto vazio, nulo ou fora dos dois formatos lança DataHoraInvalidaException")
    void de_textoInvalido_lancaExcecao(String texto) {
        assertThrows(DataHoraInvalidaException.class, () -> DataHoraDoEnsaio.de(texto));
    }
}
