package com.puntotres.packinglist.service.expediciones;

/**
 * La línea roja que el programa pinta encima del campo Article:
 * {@code EXPEDICI0:1532 CAIXA:6 PALET:1}. Es lo único que dice en qué
 * expedición, caja y palet va a caer la línea siguiente.
 */
public record EstadoExpedicion(int expedicion, int caja, int palet) {
}
