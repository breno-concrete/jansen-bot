package com.jansen.bot.rehearsal.domain;

import org.jspecify.annotations.Nullable;

/** Um "não" do relatório (FR-007); {@code motivo} é null quando o integrante não informou. */
public record MotivoDoNao(String integranteId, @Nullable String motivo) {}
