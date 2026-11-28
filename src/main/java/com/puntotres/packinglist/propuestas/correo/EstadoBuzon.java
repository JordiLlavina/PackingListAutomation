package com.puntotres.packinglist.propuestas.correo;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Cómo va la entrada por correo, para la línea de la bandeja. Es la única
 * forma de enterarse de que el secreto del buzón ha caducado: nadie recibe un
 * correo diciéndolo.
 *
 * @param configurado       si hay buzón
 * @param direccion         la dirección del buzón
 * @param ultimoSondeoBueno cuándo se habló con el buzón por última vez sin fallo; null si nunca
 * @param fallo             el motivo del último fallo, si el último sondeo falló; null si fue bien
 */
public record EstadoBuzon(boolean configurado, String direccion, LocalDateTime ultimoSondeoBueno, String fallo) {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    /** Si hay algo que arreglar. */
    public boolean error() {
        return fallo != null;
    }

    /** La línea que se enseña. */
    public String texto() {
        if (!configurado) {
            return "La entrada por correo no está configurada.";
        }
        String ultimo = ultimoSondeoBueno == null ? "nunca" : HORA.format(ultimoSondeoBueno);
        if (fallo != null) {
            return "La entrada por correo está fallando: " + fallo + " · último sondeo bueno: " + ultimo;
        }
        return ultimoSondeoBueno == null
                ? "La entrada por correo está configurada (" + direccion + "): todavía no se ha mirado el buzón."
                : "La entrada por correo funciona (" + direccion + ") · último sondeo " + ultimo;
    }
}
