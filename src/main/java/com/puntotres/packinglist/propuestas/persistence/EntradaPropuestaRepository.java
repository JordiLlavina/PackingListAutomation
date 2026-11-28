package com.puntotres.packinglist.propuestas.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a las entradas del centro de propuestas. */
public interface EntradaPropuestaRepository extends JpaRepository<EntradaPropuesta, Long> {

    /** La entrada de ese correo, si ya se guardó: el mismo correo no entra dos veces. */
    Optional<EntradaPropuesta> findByIdMensaje(String idMensaje);

    @Query("select e.id from EntradaPropuesta e where e.estado in :estados order by e.id")
    List<Long> idsEnEstado(@Param("estados") Collection<EstadoEntrada> estados);

    List<EntradaPropuesta> findByEstadoInOrderByIdDesc(Collection<EstadoEntrada> estados);

    List<EntradaPropuesta> findAllByOrderByIdDesc(Pageable pagina);

    long countByEstado(EstadoEntrada estado);

    /**
     * Las que no se han podido leer y no tienen ninguna propuesta pendiente: lo que espera a una persona y no se
     * cuenta ya por sus propuestas.
     */
    @Query("""
            select count(e) from EntradaPropuesta e
            where e.estado = com.puntotres.packinglist.propuestas.persistence.EstadoEntrada.ERROR
              and not exists (select 1 from PropuestaIa p where p.entradaId = e.id
                  and p.estado = com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta.PENDIENTE)""")
    long enErrorSinPropuestaPendiente();

    /** Las últimas que traen algún documento: las que se pueden usar en una prueba de modelos. */
    @Query("""
            select e from EntradaPropuesta e
            where exists (select 1 from DocumentoEntrada d where d.entradaId = e.id)
            order by e.id desc""")
    List<EntradaPropuesta> ultimasConDocumentos(Pageable pagina);
}
