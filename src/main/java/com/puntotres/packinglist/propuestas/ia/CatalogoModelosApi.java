package com.puntotres.packinglist.propuestas.ia;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Qué modelos ofrece hoy la API. Es una interfaz para que el aviso de modelos
 * nuevos se pruebe con una lista de mentira: la de verdad es
 * {@link CatalogoModelosAnthropic}.
 *
 * Dice qué modelos <b>existen</b>, no cuánto cuestan ni si aceptan la petición
 * que hace el programa: por eso un modelo que aparece aquí no se activa solo.
 */
public interface CatalogoModelosApi {

    /** Un modelo de la API: su id, el nombre con que se enseña y desde cuándo existe. */
    record ModeloApi(String id, String nombre, LocalDateTime publicado) {
    }

    /** Si hay con qué preguntar. */
    boolean disponible();

    /**
     * Todos los modelos que la API ofrece.
     *
     * @throws RuntimeException si la consulta falla; quien llama lo trata como «hoy no se sabe»
     */
    List<ModeloApi> modelos();
}
