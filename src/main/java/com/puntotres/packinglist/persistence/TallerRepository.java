package com.puntotres.packinglist.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a los talleres. */
public interface TallerRepository extends JpaRepository<Taller, Long> {
}
