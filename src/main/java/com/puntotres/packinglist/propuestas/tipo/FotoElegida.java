package com.puntotres.packinglist.propuestas.tipo;

/** Una imagen que la persona ha marcado al aceptar, ya como JPEG reducido. */
public record FotoElegida(String nombre, byte[] jpeg) {
}
