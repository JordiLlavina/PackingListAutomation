package com.puntotres.packinglist.propuestas.persistence;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a las propuestas. */
public interface PropuestaIaRepository extends JpaRepository<PropuestaIa, Long> {

    List<PropuestaIa> findByEntradaIdOrderById(Long entradaId);

    List<PropuestaIa> findByEntradaIdInOrderById(Collection<Long> entradas);

    List<PropuestaIa> findByEstadoOrderByIdDesc(EstadoPropuesta estado);

    List<PropuestaIa> findByEntradaIdAndEstado(Long entradaId, EstadoPropuesta estado);

    long countByEstado(EstadoPropuesta estado);

    /** Las de esos tipos en ese estado, de la más reciente a la más antigua: la lista de {@code /app}. */
    List<PropuestaIa> findByTipoInAndEstadoOrderByIdDesc(Collection<String> tipos, EstadoPropuesta estado);

    /** Las ya resueltas de esos tipos, la última resuelta primero. */
    List<PropuestaIa> findByTipoInAndEstadoNotOrderByResueltaEnDesc(Collection<String> tipos, EstadoPropuesta estado,
                                                                    org.springframework.data.domain.Pageable pagina);

    long countByTipoInAndEstado(Collection<String> tipos, EstadoPropuesta estado);

    /**
     * Pasa la propuesta a ACEPTADA solo si sigue PENDIENTE, en una sentencia:
     * de dos clics seguidos en «Aceptar», el segundo espera al primero y no
     * encuentra nada que cambiar, así que no se escribe dos veces.
     *
     * @return 1 si se ha quedado con ella, 0 si ya no estaba pendiente
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PropuestaIa p set p.estado = com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta.ACEPTADA,
                                     p.resueltaEn = :cuando
            where p.id = :id
              and p.estado = com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta.PENDIENTE""")
    int reclamar(@Param("id") Long id, @Param("cuando") LocalDateTime cuando);
}
