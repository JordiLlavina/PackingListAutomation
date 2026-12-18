package com.puntotres.packinglist.service.expediciones;

import java.util.List;

/**
 * La pantalla «Entrada Caixes» del programa, ya leída: los tipos de caja
 * ordenados y lo que el ERP propone (la última caja abierta, su tipo y su
 * palet). Reabrir una caja que ya existe es aceptar su número otra vez.
 *
 * @param tipoPropuesto id del tipo que el ERP trae elegido, o {@code null}
 */
public record FormularioCaja(List<TipoCaja> tipos, String tipoPropuesto, Integer cajaPropuesta,
        Integer paletPropuesto) {
}
