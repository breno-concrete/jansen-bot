package com.jansen.bot.rehearsal.adapters.out.persistence;

import com.jansen.bot.rehearsal.domain.Ensaio;
import com.jansen.bot.rehearsal.domain.TipoEnsaio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface EnsaioJpaRepository extends JpaRepository<EnsaioJpaEntity, String> {

    List<EnsaioJpaEntity> findByStatus(Ensaio.Status status);

    Optional<EnsaioJpaEntity> findFirstByOrderByCriadoEmDesc();

    Optional<EnsaioJpaEntity> findFirstByTipoOrderByCriadoEmDesc(TipoEnsaio tipo);
}
