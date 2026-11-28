package com.puntotres.packinglist.propuestas.correo;

import java.time.LocalDateTime;

/**
 * Un correo de la bandeja de entrada del buzón, <b>sin sus adjuntos</b>: esos
 * se piden aparte ({@link Buzon#adjuntos}) y solo cuando ya se sabe que el
 * remitente puede reenviar.
 *
 * @param id           con el que el buzón lo nombra hoy (cambia al moverlo de carpeta)
 * @param idMensaje    el identificador del mensaje en internet, que no cambia: lo que impide leerlo dos veces
 * @param cuerpo       el cuerpo entero, en texto
 * @param cuerpoPropio la parte del cuerpo que es propia de este correo y no del hilo, si el buzón la separa; vacío si no
 */
public record CorreoRecibido(String id, String idMensaje, String deNombre, String deCorreo, String asunto,
                             String cuerpo, String cuerpoPropio, LocalDateTime recibido) {
}
