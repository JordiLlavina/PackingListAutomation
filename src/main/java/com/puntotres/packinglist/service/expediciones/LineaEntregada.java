package com.puntotres.packinglist.service.expediciones;

import java.math.BigDecimal;

/**
 * Una línea ya grabada en la expedición: de la consulta «Caixes» (con
 * descripción) o de la tabla de la propia pantalla de entrega (sin ella).
 *
 * @param descripcion {@code null} si la página no la trae
 */
public record LineaEntregada(String codigo, String descripcion, BigDecimal cantidad, Integer caja,
        Integer palet) {
}
