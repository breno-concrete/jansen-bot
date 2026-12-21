package com.jansen.bot.rehearsal.domain;

import java.time.Instant;

/** Chegada de um integrante ao ensaio (FR-012, data-model.md § Presenca). */
public record Presenca(String integranteId, Instant chegouEm) {}
