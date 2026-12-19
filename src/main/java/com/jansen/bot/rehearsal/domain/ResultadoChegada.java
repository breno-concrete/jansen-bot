package com.jansen.bot.rehearsal.domain;

/** O que aconteceu com um "cheguei" (FR-012 a FR-015). Só {@code REGISTRADA} muda o ensaio. */
public enum ResultadoChegada {
    REGISTRADA,
    /** Já havia chegada: o primeiro horário fica (FR-015). */
    JA_REGISTRADA,
    /** Quem não votou SIM não registra chegada (FR-012). */
    NAO_CONFIRMOU,
    FORA_DA_JANELA
}
