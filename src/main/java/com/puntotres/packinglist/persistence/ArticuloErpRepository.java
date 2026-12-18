package com.puntotres.packinglist.persistence;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ArticuloErpRepository extends JpaRepository<ArticuloErp, String> {

    long countByOrigen(ArticuloErp.Origen origen);

    @Query("select max(a.actualizado) from ArticuloErp a where a.origen = com.puntotres.packinglist.persistence.ArticuloErp.Origen.EXCEL")
    LocalDateTime ultimaImportacion();
}
