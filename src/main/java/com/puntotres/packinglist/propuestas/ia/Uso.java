package com.puntotres.packinglist.propuestas.ia;

/** Lo que ha gastado una llamada al modelo: los cuatro contadores de tokens de la API y lo que tardó. */
public record Uso(long entrada, long salida, long cacheLeidos, long cacheEscritos, double segundos) {
}
