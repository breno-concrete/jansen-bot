package com.jansen.bot.rehearsal.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Resposta de um integrante a um ensaio (data-model.md § Voto).
 * {@code respondidoEm} é null enquanto o voto está pendente. {@code motivo} é o porquê do "não" (FR-007)
 * e {@code aguardandoMotivo} indica pedido de motivo em aberto (FR-009).
 */
public record Voto(
        String integranteId,
        String ensaioId,
        Escolha escolha,
        @Nullable Instant respondidoEm,
        @Nullable String motivo,
        boolean aguardandoMotivo) {

    /** Voto sem motivo e sem pedido de motivo em aberto (spec-001). */
    public Voto(String integranteId, String ensaioId, Escolha escolha, @Nullable Instant respondidoEm) {
        this(integranteId, ensaioId, escolha, respondidoEm, null, false);
    }

    /**
     * {@code NAO_RESPONDEU} só é atribuído pelo sistema ao encerrar por prazo (FR-009),
     * nunca escolhido pelo integrante.
     */
    public enum Escolha {
        SIM,
        NAO,
        NAO_RESPONDEU
    }
}
