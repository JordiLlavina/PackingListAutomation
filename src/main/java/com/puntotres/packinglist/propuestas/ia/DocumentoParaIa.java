package com.puntotres.packinglist.propuestas.ia;

/** Un documento tal como se le manda al modelo: su número (desde 1) es con el que el modelo dice de dónde sale cada cosa. */
public record DocumentoParaIa(int indice, String nombre, String mime, byte[] bytes) {
}
