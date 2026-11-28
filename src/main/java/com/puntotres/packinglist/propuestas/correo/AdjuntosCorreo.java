package com.puntotres.packinglist.propuestas.correo;

import java.util.List;

import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;

/**
 * Los ficheros de un correo.
 *
 * @param adjuntos         los descargados
 * @param demasiadoGrandes los nombres de los que no se han descargado por pasar del tamaño admitido
 */
public record AdjuntosCorreo(List<Adjunto> adjuntos, List<String> demasiadoGrandes) {

    /** Un correo sin ficheros. */
    public static final AdjuntosCorreo NINGUNO = new AdjuntosCorreo(List.of(), List.of());
}
