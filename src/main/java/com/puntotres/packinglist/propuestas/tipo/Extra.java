package com.puntotres.packinglist.propuestas.tipo;

/**
 * Algo que la persona añade al aceptar y que no venía en la entrada: hoy, la
 * nota de voz de una orden al taller.
 *
 * @param duracionSeg los segundos de una nota de voz; null en lo demás
 */
public record Extra(String nombre, String mime, byte[] bytes, Integer duracionSeg) {
}
