package com.puntotres.packinglist.web;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

import com.puntotres.packinglist.service.cargamodelos.LoteCarga;

import jakarta.annotation.PreDestroy;

/**
 * Los modelos del catálogo que se están editando en la sesión del usuario,
 * uno por id de modelo: otro hueco que el de {@link CargaModelosEnCurso}, para
 * que abrir «Editar» no tire una carga en batería a medias, y por id para que
 * dos pestañas con dos modelos no se mezclen. Cada edición guarda también la
 * temporada con la que estaba filtrado el catálogo, para volver a él igual.
 *
 * Los ficheros de cada edición viven en su directorio temporal (con el
 * prefijo de los del corte, que barre {@link LimpiezaDirectoriosCorte}), que se
 * borra al guardar, al cancelar, al volver a abrir el mismo modelo y al
 * caducar la sesión.
 */
@Component
@SessionScope
public class EdicionesModeloEnCurso {

    /**
     * Una edición en marcha: su lote y adónde volver del catálogo (la
     * temporada y si enseñaba las temporadas inactivas).
     */
    public record Edicion(LoteCarga lote, Long temporadaCatalogo, boolean inactivasCatalogo) {
    }

    private final Map<Long, Edicion> ediciones = new HashMap<>();

    public synchronized Optional<Edicion> de(Long modeloId) {
        return Optional.ofNullable(ediciones.get(modeloId));
    }

    /** Empieza la edición de ese modelo; la que hubiera del mismo modelo se tira. */
    public synchronized void empezar(Long modeloId, LoteCarga lote, Long temporadaCatalogo) {
        empezar(modeloId, lote, temporadaCatalogo, false);
    }

    /** Como la otra, recordando si el catálogo enseñaba las temporadas inactivas. */
    public synchronized void empezar(Long modeloId, LoteCarga lote, Long temporadaCatalogo,
                                     boolean inactivasCatalogo) {
        terminar(modeloId);
        ediciones.put(modeloId, new Edicion(lote, temporadaCatalogo, inactivasCatalogo));
    }

    /** Guardada o cancelada: el lote se suelta y su directorio se borra. */
    public synchronized void terminar(Long modeloId) {
        Edicion edicion = ediciones.remove(modeloId);
        if (edicion != null) {
            edicion.lote().cancelar();
            CorteEnCurso.borrar(edicion.lote().directorio());
        }
    }

    @PreDestroy
    public synchronized void alCerrarLaSesion() {
        Map.copyOf(ediciones).keySet().forEach(this::terminar);
    }
}
