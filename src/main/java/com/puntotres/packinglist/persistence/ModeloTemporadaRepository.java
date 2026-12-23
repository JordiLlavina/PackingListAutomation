package com.puntotres.packinglist.persistence;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Acceso a los vínculos modelo ↔ temporada. */
public interface ModeloTemporadaRepository extends JpaRepository<ModeloTemporada, ModeloTemporadaId> {

    /**
     * Los modelos que van en alguna temporada y en NINGUNA activa: los que el
     * catálogo y la app de modelos esconden. Un modelo sin temporada no sale
     * (no va «solo en temporadas inactivas»), ni uno que va en una inactiva y
     * en una activa.
     */
    @Query("""
            select distinct mt.modeloId from ModeloTemporada mt
            where not exists (
                select 1 from ModeloTemporada otro, TemporadaGuardada t
                where otro.modeloId = mt.modeloId and t.id = otro.temporadaId and t.activa = true)""")
    Set<Long> idsSoloEnTemporadasInactivas();

    List<ModeloTemporada> findByTemporadaId(Long temporadaId);

    List<ModeloTemporada> findByModeloId(Long modeloId);

    void deleteByTemporadaId(Long temporadaId);

    void deleteByModeloId(Long modeloId);
}
