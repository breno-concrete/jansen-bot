package com.jansen.bot.rehearsal.ports;

import com.jansen.bot.rehearsal.domain.TipoEnsaio;

import java.util.List;
import java.util.Map;

/**
 * Out-port de consulta dos integrantes que podem votar (FR-003, FR-018): telefones do cadastro
 * vigente convocados para o {@code tipo} do ensaio (FR-019), já sem quem nunca recebe
 * mensagem de ensaio (ex.: projeção). A exclusão de quem
 * solicitou o ensaio (a líder) é feita pelo {@code RehearsalVotingService}.
 */
public interface IntegranteRepositoryPort {

    List<String> buscarTelefonesElegiveis(TipoEnsaio tipo);

    /** Os mesmos elegíveis de {@link #buscarTelefonesElegiveis}, na ordem do cadastro: telefone → nome. */
    Map<String, String> buscarNomesElegiveis(TipoEnsaio tipo);
}
