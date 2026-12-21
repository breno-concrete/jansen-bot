package com.jansen.bot.rehearsal.adapters.in;

import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import org.jspecify.annotations.Nullable;

/** Comando reconhecido numa mensagem; {@code tipo} é null quando o integrante não o disse (FR-022). */
public record ComandoInterpretado(Comando comando, @Nullable TipoEnsaio tipo) {

    public enum Comando {
        CHEGUEI,
        ACABOU
    }
}
