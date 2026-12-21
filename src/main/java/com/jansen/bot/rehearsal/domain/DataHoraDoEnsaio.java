package com.jansen.bot.rehearsal.domain;

import com.jansen.bot.exception.DataHoraInvalidaException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Optional;

/**
 * Data e hora do ensaio (research D7): guarda o texto para exibição e calcula o instante no fuso de
 * São Paulo. Aceita {@code dd/MM/yyyy HH:mm} e {@code yyyy-MM-dd HH:mm}; datas impossíveis (31/02) são recusadas.
 */
public final class DataHoraDoEnsaio {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private static final List<DateTimeFormatter> FORMATOS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT));

    private final String texto;
    private final Instant instante;

    private DataHoraDoEnsaio(String texto, Instant instante) {
        this.texto = texto;
        this.instante = instante;
    }

    /** @throws DataHoraInvalidaException se o texto for nulo, vazio ou não casar com os formatos aceitos */
    public static DataHoraDoEnsaio de(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new DataHoraInvalidaException(texto);
        }
        String aparado = texto.trim();
        return FORMATOS.stream()
                .map(formato -> tentar(aparado, formato))
                .flatMap(Optional::stream)
                .findFirst()
                .map(instante -> new DataHoraDoEnsaio(aparado, instante))
                .orElseThrow(() -> new DataHoraInvalidaException(texto));
    }

    private static Optional<Instant> tentar(String texto, DateTimeFormatter formato) {
        try {
            return Optional.of(LocalDateTime.parse(texto, formato).atZone(FUSO).toInstant());
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    public String texto() {
        return texto;
    }

    public Instant instante() {
        return instante;
    }
}
