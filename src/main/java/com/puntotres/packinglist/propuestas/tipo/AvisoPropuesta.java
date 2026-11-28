package com.puntotres.packinglist.propuestas.tipo;

/**
 * Un aviso de una propuesta. Lleva su {@code campo} como pieza suelta (vacío
 * = habla de la propuesta entera): en la pantalla va junto a ese campo y nunca
 * se busca el nombre dentro de la frase. Solo los que piden {@code revisar}
 * se destacan; los demás informan (una conversión hecha, con su cuenta).
 */
public record AvisoPropuesta(String campo, String texto, boolean revisar) {
}
