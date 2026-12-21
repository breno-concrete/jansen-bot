package com.jansen.bot.exception;

/** FR-027: já existe ensaio do mesmo tipo com votação aberta; a líder precisa esperar ele encerrar. */
public class EnsaioDoMesmoTipoAbertoException extends RuntimeException {

    private final String dataHora;

    public EnsaioDoMesmoTipoAbertoException(String tipo, String dataHora) {
        super("Já existe um ensaio " + tipo + " com votação aberta, marcado para " + dataHora
                + ". Espere a votação dele encerrar para marcar outro do mesmo tipo.");
        this.dataHora = dataHora;
    }

    public String dataHora() {
        return dataHora;
    }
}
