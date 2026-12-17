package com.jansen.bot.rehearsal.ports;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;

import java.util.List;
import java.util.Optional;

/**
 * Out-port de persistência de {@link Ensaio} (contracts/rehearsal-ports.md).
 * Implementado por um adapter em {@code adapters/out/persistence}.
 */
public interface RehearsalRepositoryPort {

    void salvar(Ensaio ensaio);

    Optional<Ensaio> buscarPorId(String ensaioId);

    List<Ensaio> buscarComVotacaoAberta();

    /** Ensaio criado por último, aberto ou encerrado; {@code tipo} null não filtra (FR-013). */
    Optional<Ensaio> buscarMaisRecente(TipoEnsaio tipo);
}
