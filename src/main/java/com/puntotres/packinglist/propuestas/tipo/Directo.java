package com.puntotres.packinglist.propuestas.tipo;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Lo que sale de intentar un envío directo, el que no pasa por la bandeja
 * ({@link TipoPropuesta#directo}). O se ha enviado —y entonces lleva lo que
 * queda en el historial— o no, con el motivo: lo que no se envía directo no
 * se pierde, sigue el camino normal y acaba como propuesta pendiente.
 *
 * @param resultado a dónde ha ido ({@code modificacion:31}); null si no se ha enviado
 * @param motivo    por qué no se ha enviado, para decírselo a la persona; null si sí
 */
public record Directo(boolean enviado, String titulo, ObjectNode datos, String resultado, String motivo) {

    public static Directo enviado(String titulo, ObjectNode datos, String resultado) {
        return new Directo(true, titulo, datos, resultado, null);
    }

    public static Directo no(String motivo) {
        return new Directo(false, null, null, null, motivo);
    }
}
