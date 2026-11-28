package com.puntotres.packinglist.propuestas.correo;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * El buzón de los tests: los correos los pone cada test en {@link #bandeja}
 * (y sus ficheros en {@link #ficheros}), y aquí queda apuntado a qué carpeta
 * se movió cada uno, de cuáles se pidieron los adjuntos y qué se contestó.
 * Ningún test habla con Microsoft.
 */
public class BuzonFalso implements Buzon {

    /** Un correo enviado desde el buzón. */
    public record Enviado(String para, String asunto, String texto) {
    }

    public final List<CorreoRecibido> bandeja = new CopyOnWriteArrayList<>();

    /** Los ficheros de cada correo, por su id; uno que no esté aquí no trae ninguno. */
    public final Map<String, AdjuntosCorreo> ficheros = new ConcurrentHashMap<>();

    public final Map<String, Carpeta> movidos = new ConcurrentHashMap<>();
    public final List<Enviado> enviados = new CopyOnWriteArrayList<>();

    /** Los ids de los correos de los que se han pedido los adjuntos. */
    public final List<String> descargas = new CopyOnWriteArrayList<>();

    /** Lo que lanza {@link #pendientes()}, si no es null. */
    public volatile RuntimeException falloAlLeer;

    /** Lo que lanza {@link #mover}, si no es null. */
    public volatile RuntimeException falloAlMover;

    /** El id del correo cuyos adjuntos no se dejan bajar, si no es null. */
    public volatile String adjuntosRotosDe;

    public void reiniciar() {
        bandeja.clear();
        ficheros.clear();
        movidos.clear();
        enviados.clear();
        descargas.clear();
        falloAlLeer = null;
        falloAlMover = null;
        adjuntosRotosDe = null;
    }

    @Override
    public boolean disponible() {
        return true;
    }

    /** Los que siguen en la bandeja de entrada: los movidos ya no salen. */
    @Override
    public List<CorreoRecibido> pendientes() {
        if (falloAlLeer != null) {
            throw falloAlLeer;
        }
        return bandeja.stream().filter(correo -> !movidos.containsKey(correo.id())).toList();
    }

    @Override
    public AdjuntosCorreo adjuntos(String id) {
        descargas.add(id);
        if (id.equals(adjuntosRotosDe)) {
            throw new BuzonFallido("No se ha podido descargar un adjunto (HTTP 500)");
        }
        return ficheros.getOrDefault(id, AdjuntosCorreo.NINGUNO);
    }

    @Override
    public void mover(String id, Carpeta carpeta) {
        if (falloAlMover != null) {
            throw falloAlMover;
        }
        movidos.put(id, carpeta);
    }

    @Override
    public void enviar(String para, String asunto, String texto) {
        enviados.add(new Enviado(para, asunto, texto));
    }
}
