package com.puntotres.packinglist.propuestas.correo;

import java.util.List;

/**
 * El buzón reservado al que se reenvían los correos para el centro de
 * propuestas. Es una interfaz para que el canal de correo se pruebe con un
 * buzón de mentira y ningún test hable con Microsoft: el de verdad es
 * {@link BuzonGraph}; sin configurar, {@link BuzonDesactivado}.
 *
 * El programa es quien sale a preguntar (sondeo): no hay webhooks ni nada que
 * entre al servidor.
 */
public interface Buzon {

    /** Las dos carpetas a las que se mueve un correo ya tratado, para que la bandeja de entrada quede vacía. */
    enum Carpeta {
        PROCESADOS("Procesados"),
        RECHAZADOS("Rechazados");

        private final String nombre;

        Carpeta(String nombre) {
            this.nombre = nombre;
        }

        /** Como se llama la carpeta en el buzón. */
        public String nombre() {
            return nombre;
        }
    }

    /** Si hay buzón con el que hablar. */
    boolean disponible();

    /**
     * Los correos de la bandeja de entrada, del más antiguo al más nuevo, sin sus adjuntos.
     *
     * @throws BuzonFallido si no se puede hablar con el buzón
     */
    List<CorreoRecibido> pendientes();

    /**
     * Los ficheros de un correo. Se piden aparte y después de validar al
     * remitente: no se descarga nada de quien no puede reenviar, y un adjunto
     * que no se deja bajar estropea su correo, no el sondeo entero.
     *
     * @throws BuzonFallido si no se puede hablar con el buzón
     */
    AdjuntosCorreo adjuntos(String id);

    /**
     * Saca un correo de la bandeja de entrada.
     *
     * @throws BuzonFallido si no se puede hablar con el buzón
     */
    void mover(String id, Carpeta carpeta);

    /**
     * Manda un correo de texto desde el buzón.
     *
     * @throws BuzonFallido si no se puede hablar con el buzón
     */
    void enviar(String para, String asunto, String texto);
}
