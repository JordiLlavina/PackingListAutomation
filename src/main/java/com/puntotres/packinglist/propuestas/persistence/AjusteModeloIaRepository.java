package com.puntotres.packinglist.propuestas.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso al modelo elegido para cada lectura. */
public interface AjusteModeloIaRepository extends JpaRepository<AjusteModeloIa, String> {
}
