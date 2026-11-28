package com.puntotres.packinglist.propuestas.correo;

/** No se ha podido hablar con el buzón; el mensaje está pensado para enseñarse en la pantalla. */
public class BuzonFallido extends RuntimeException {

    public BuzonFallido(String mensaje) {
        super(mensaje);
    }

    public BuzonFallido(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
