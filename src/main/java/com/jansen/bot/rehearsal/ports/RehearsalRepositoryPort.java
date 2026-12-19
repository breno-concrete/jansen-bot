package com.jansen.bot.rehearsal.ports;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Out-port de persistência de {@link Ensaio} (contracts/rehearsal-ports.md).
 * Implementado por um adapter em {@code adapters/out/persistence}.
 */
public interface RehearsalRepositoryPort {

    void salvar(Ensaio ensaio);

    Optional<Ensaio> buscarPorId(String ensaioId);

    List<Ensaio> buscarComVotacaoAberta();

    /** Ensaio criado por último, aberto ou encerrado; {@code tipo} null não filtra (FR-013). */
    Optional<Ensaio> buscarMaisRecente(@Nullable TipoEnsaio tipo);

    /** Ensaio criado por último com {@code decisaoFinal == PENDENTE}, em qualquer status; {@code tipo} null não filtra (FR-005). */
    Optional<Ensaio> buscarMaisRecenteComDecisaoPendente(@Nullable TipoEnsaio tipo);

    /** Ensaios com votação aberta em que o voto do integrante (telefone normalizado) aguarda o motivo (FR-009). */
    List<Ensaio> buscarAguardandoMotivo(String integranteId);

    /** Ensaios com {@code decisaoFinal == CONFIRMADO}, em qualquer status da votação (FR-012). */
    List<Ensaio> buscarConfirmados();
}
