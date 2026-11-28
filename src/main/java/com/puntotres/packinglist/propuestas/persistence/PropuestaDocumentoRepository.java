package com.puntotres.packinglist.propuestas.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso al enlace entre propuestas y documentos. */
public interface PropuestaDocumentoRepository extends JpaRepository<PropuestaDocumento, Long> {

    List<PropuestaDocumento> findByPropuestaIdOrderByDocumentoId(Long propuestaId);

    void deleteByPropuestaId(Long propuestaId);
}
