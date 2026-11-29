package com.puntotres.packinglist.propuestas.tipo;

/**
 * El usuario de la app de modelos a nombre de quien se acepta, se descarta o
 * se envía algo: el que tiene la sesión abierta en {@code /app}, el dueño del
 * token de Claude o el remitente validado de un correo. La pantalla del menú
 * no tiene login y no trae a nadie.
 */
public record QuienAcepta(Long usuarioId, String nombre) {
}
