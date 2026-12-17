package com.jansen.bot.rehearsal.adapters.out.persistence;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface EnsaioJpaRepository extends JpaRepository<EnsaioJpaEntity, String> {

    List<EnsaioJpaEntity> findByStatus(Ensaio.Status status);

    Optional<EnsaioJpaEntity> findFirstByOrderByCriadoEmDesc();

    Optional<EnsaioJpaEntity> findFirstByTipoOrderByCriadoEmDesc(TipoEnsaio tipo);

    Optional<EnsaioJpaEntity> findFirstByDecisaoFinalOrderByCriadoEmDesc(Ensaio.DecisaoFinal decisaoFinal);

    Optional<EnsaioJpaEntity> findFirstByTipoAndDecisaoFinalOrderByCriadoEmDesc(
            TipoEnsaio tipo, Ensaio.DecisaoFinal decisaoFinal);
}
