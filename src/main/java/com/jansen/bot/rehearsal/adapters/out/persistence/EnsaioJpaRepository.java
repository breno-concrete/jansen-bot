package com.jansen.bot.rehearsal.adapters.out.persistence;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EnsaioJpaRepository extends JpaRepository<EnsaioJpaEntity, String> {

    List<EnsaioJpaEntity> findByStatus(Ensaio.Status status);

    List<EnsaioJpaEntity> findByDecisaoFinal(Ensaio.DecisaoFinal decisaoFinal);

    Optional<EnsaioJpaEntity> findFirstByOrderByCriadoEmDesc();

    Optional<EnsaioJpaEntity> findFirstByTipoOrderByCriadoEmDesc(TipoEnsaio tipo);

    Optional<EnsaioJpaEntity> findFirstByDecisaoFinalOrderByCriadoEmDesc(Ensaio.DecisaoFinal decisaoFinal);

    Optional<EnsaioJpaEntity> findFirstByTipoAndDecisaoFinalOrderByCriadoEmDesc(
            TipoEnsaio tipo, Ensaio.DecisaoFinal decisaoFinal);

    @Query(
            """
            select distinct e from EnsaioJpaEntity e join e.votos v
            where e.status = :status and v.integranteId = :integranteId and v.aguardandoMotivo = true
            """)
    List<EnsaioJpaEntity> buscarAguardandoMotivo(
            @Param("status") Ensaio.Status status, @Param("integranteId") String integranteId);
}
