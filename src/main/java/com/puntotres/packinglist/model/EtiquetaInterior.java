package com.puntotres.packinglist.model;

import java.util.List;
import java.util.Optional;

/** Lo que puede decir un artículo de su etiqueta de cartón interior. Las opciones las fijó el usuario. */
public final class EtiquetaInterior {

    public static final List<String> OPCIONES = List.of("SI lleva", "NO lleva", "SI lleva 2 diferentes");

    private EtiquetaInterior() {
    }

    /** La opción tal como se guarda, sin mirar mayúsculas ni espacios de los lados. */
    public static Optional<String> opcion(String texto) {
        return texto == null ? Optional.empty()
                : OPCIONES.stream().filter(opcion -> opcion.equalsIgnoreCase(texto.trim())).findFirst();
    }
}
