package com.puntotres.packinglist.service.expediciones;

/**
 * Algo que el programa del ERP no ha hecho, con el porqué, para que la
 * pantalla sepa qué decir y qué ofrecer.
 */
public class ErrorMagaprod extends RuntimeException {

    public enum Motivo {
        /** El ERP ha rechazado lo que se le ha mandado (su mensaje va en el texto). Se corrige y se repite. */
        DATOS,
        /** No se llega al servidor del ERP (fuera de la red, servidor parado, tiempo agotado). */
        SIN_CONEXION,
        /** La sesión del ERP se ha perdido y no se ha podido rehacer: hay que volver a entrar. */
        SESION,
        /**
         * Se ha mandado una línea y no se sabe si el ERP la ha grabado (se cortó la
         * conexión a mitad). NUNCA se reintenta sola: se mira «En cajas» antes de repetir,
         * o la línea saldría dos veces en el albarán.
         */
        RESPUESTA_INCIERTA
    }

    private final Motivo motivo;

    public ErrorMagaprod(Motivo motivo, String mensaje) {
        super(mensaje);
        this.motivo = motivo;
    }

    public ErrorMagaprod(Motivo motivo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.motivo = motivo;
    }

    public Motivo getMotivo() {
        return motivo;
    }
}
