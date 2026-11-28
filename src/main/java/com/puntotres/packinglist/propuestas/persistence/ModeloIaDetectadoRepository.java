package com.puntotres.packinglist.propuestas.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a los modelos nuevos de los que se ha avisado. */
public interface ModeloIaDetectadoRepository extends JpaRepository<ModeloIaDetectado, String> {

    List<ModeloIaDetectado> findByVistoFalseOrderByPublicadoDesc();
}
