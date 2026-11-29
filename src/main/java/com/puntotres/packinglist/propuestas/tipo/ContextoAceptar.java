package com.puntotres.packinglist.propuestas.tipo;

import java.util.List;

/**
 * Lo que rodea a un «aceptar» y no son los datos del formulario: quién acepta
 * (null desde la pantalla del menú, que no tiene login) y lo que añade en ese
 * momento.
 */
public record ContextoAceptar(QuienAcepta quien, List<Extra> extras) {

    /** Desde la pantalla del menú: nadie conocido y nada añadido. */
    public static final ContextoAceptar SIN_USUARIO = new ContextoAceptar(null, List.of());

    public ContextoAceptar {
        extras = extras == null ? List.of() : List.copyOf(extras);
    }

    public static ContextoAceptar de(QuienAcepta quien) {
        return new ContextoAceptar(quien, List.of());
    }
}
