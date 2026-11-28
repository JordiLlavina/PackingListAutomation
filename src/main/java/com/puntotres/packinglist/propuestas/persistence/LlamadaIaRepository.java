package com.puntotres.packinglist.propuestas.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a las llamadas al modelo. */
public interface LlamadaIaRepository extends JpaRepository<LlamadaIa, Long> {

    /** Las de lecturas reales: las que cuentan en el coste medido. */
    List<LlamadaIa> findByPruebaFalse();

    List<LlamadaIa> findByEntradaIdAndPruebaFalseOrderById(Long entradaId);

    List<LlamadaIa> findByPruebaIdOrderById(String pruebaId);
}
