package com.puntotres.packinglist.propuestas.ia;

import com.fasterxml.jackson.databind.JsonNode;

/** Lo que el modelo ha extraído con el esquema de un tipo: un objeto con su lista {@code elementos}. */
public record Extraccion(JsonNode json, Uso uso) {
}
