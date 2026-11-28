package com.puntotres.packinglist.propuestas.ia;

import java.util.List;

import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Quien lee con IA lo que llega al centro de propuestas. Es una interfaz para
 * que el núcleo se pruebe con un doble y ningún test llame a la API: la de
 * verdad es {@link LectorIaClaude}, y sin clave o con la lectura apagada,
 * {@link LectorIaDesactivado}.
 *
 * El modelo llega en cada llamada: lo decide el ajuste de esa lectura
 * ({@link AjustesIa}), no el lector.
 */
public interface LectorIa {

    /** Si hay con qué leer. Sin ello las entradas se guardan igual y se rellenan a mano. */
    boolean disponible();

    /**
     * Reparte los documentos entre los tipos. Solo reparte: no extrae nada.
     *
     * @throws LecturaFallida si la API falla, rechaza la petición o el modelo no existe
     */
    Clasificacion clasificar(String modelo, Material material, List<TipoPropuesta> tipos);

    /**
     * Extrae con el esquema y las instrucciones de un tipo.
     *
     * @throws LecturaFallida si la API falla, rechaza la petición o el modelo no existe
     */
    Extraccion extraer(String modelo, Material material, TipoPropuesta tipo);
}
