package com.puntotres.packinglist.propuestas.ia;

import java.util.List;

import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * El lector cuando no hay IA: sin {@code ANTHROPIC_API_KEY}, o con
 * {@code propuestas.ia.activa: false} (el perfil de los tests). No es un
 * fallo: las entradas se guardan y la propuesta se rellena a mano.
 */
public class LectorIaDesactivado implements LectorIa {

    static final String SIN_IA = "La lectura con IA no está configurada";

    @Override
    public boolean disponible() {
        return false;
    }

    @Override
    public Clasificacion clasificar(String modelo, Material material, List<TipoPropuesta> tipos) {
        throw new LecturaFallida(SIN_IA);
    }

    @Override
    public Extraccion extraer(String modelo, Material material, TipoPropuesta tipo) {
        throw new LecturaFallida(SIN_IA);
    }
}
