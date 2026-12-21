package com.jansen.bot.exception;

/** Lançada quando o texto da data e hora do ensaio não está num dos formatos aceitos (FR-002 da spec-001). */
public class DataHoraInvalidaException extends RuntimeException {

    public DataHoraInvalidaException(String texto) {
        super("Data e hora do ensaio inválida: " + texto);
    }
}
