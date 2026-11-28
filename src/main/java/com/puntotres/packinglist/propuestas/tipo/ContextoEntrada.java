package com.puntotres.packinglist.propuestas.tipo;

/**
 * Lo que rodea a lo extraído y no viene del documento: la indicación de quien
 * lo mandó («para AMI, temporada SS27») y su nombre.
 */
public record ContextoEntrada(String instruccion, String solicitante) {
}
