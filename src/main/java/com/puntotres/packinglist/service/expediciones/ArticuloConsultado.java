package com.puntotres.packinglist.service.expediciones;

import java.math.BigDecimal;

/**
 * La pantalla «Entrada article»: el ERP ha reconocido el código y propone la
 * cantidad (lo pendiente de la expedición). Todavía no se ha grabado nada:
 * se graba al confirmar la cantidad.
 *
 * @param descripcion la del ERP, recortada por él a unos 35 caracteres
 * @param cantidadPropuesta la que trae el campo; {@code null} si viene vacío
 */
public record ArticuloConsultado(String codigo, String descripcion, BigDecimal cantidadPropuesta,
        EstadoExpedicion estado) {
}
