package com.puntotres.packinglist.propuestas;

/**
 * Una entrada ha terminado de procesarse: leída, con sus propuestas guardadas,
 * o fallida tras agotar los intentos. La escucha el canal de correo para
 * contestar a quien la reenvió.
 */
public record EntradaProcesada(Long entradaId) {
}
