package com.puntotres.packinglist.propuestas.persistence;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a los adjuntos de las entradas. Los listados van sin bytes ({@link ResumenDocumento}). */
public interface DocumentoEntradaRepository extends JpaRepository<DocumentoEntrada, Long> {

    List<DocumentoEntrada> findByEntradaIdOrderById(Long entradaId);

    @Query("""
            select new com.puntotres.packinglist.propuestas.persistence.ResumenDocumento(
                d.id, d.entradaId, d.nombre, d.mime, d.tamano)
            from DocumentoEntrada d
            where d.entradaId in :entradas
            order by d.entradaId, d.id""")
    List<ResumenDocumento> resumenes(@Param("entradas") Collection<Long> entradas);
}
