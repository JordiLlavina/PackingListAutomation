package com.puntotres.packinglist.propuestas.persistence;

/** Por dónde llegó una entrada. {@code CLAUDE} está reservado para el MCP, que no existe todavía. */
public enum CanalEntrada {
    FICHERO, CORREO, CLAUDE
}
