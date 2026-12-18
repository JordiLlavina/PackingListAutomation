package com.puntotres.packinglist.service.expediciones;

import java.math.BigDecimal;

/**
 * Una fila de la consulta «Tots» (o «Pend.») de la expedición: lo que hay
 * que mandar de un artículo ({@code Qtt.}) y lo ya servido ({@code Q.S.}).
 */
public record MaterialExpedicion(String codigo, String descripcion, BigDecimal necesaria,
        BigDecimal servida) {

    /** Lo que falta por mandar; nunca negativo (se puede servir de más). */
    public BigDecimal pendiente() {
        if (necesaria == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal falta = servida == null ? necesaria : necesaria.subtract(servida);
        return falta.signum() < 0 ? BigDecimal.ZERO : falta;
    }
}
