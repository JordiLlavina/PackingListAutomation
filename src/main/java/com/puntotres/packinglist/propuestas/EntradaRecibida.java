package com.puntotres.packinglist.propuestas;

/**
 * Se acaba de guardar una entrada y queda pendiente de leer. Lo publica
 * {@link Propuestas#recibir}; quien la procesa lo escucha cuando la transacción
 * se confirma, para no leer una entrada que todavía no existe.
 */
public record EntradaRecibida(Long entradaId) {
}
