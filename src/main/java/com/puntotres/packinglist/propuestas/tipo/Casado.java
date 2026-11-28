package com.puntotres.packinglist.propuestas.tipo;

import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Lo que sale de casar un elemento extraído con lo que ya existe: el título
 * de una línea para la lista, los datos del formulario y sus avisos.
 */
public record Casado(String titulo, ObjectNode datos, List<AvisoPropuesta> avisos) {
}
