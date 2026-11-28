package com.puntotres.packinglist.propuestas.persistence;

/** Un documento de una entrada sin sus bytes, para listarlo sin cargar megas. */
public record ResumenDocumento(Long id, Long entradaId, String nombre, String mime, int tamano) {
}
