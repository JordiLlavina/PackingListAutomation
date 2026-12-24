package com.puntotres.packinglist.service.embalaje;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

import com.puntotres.packinglist.model.DatosHojaEmbalaje;
import com.puntotres.packinglist.model.DatosHojaEmbalaje.DestinacionHoja;

/**
 * En AMI la info de embalaje es una hoja por destinación (petición del
 * usuario, diciembre de 2026); en los demás clientes, una con todas.
 *
 * Las hojas de una misma generación solo se diferencian en su destinación, con
 * sus pedidos y sus líneas de reparto: el resto, también el nº de envío, es
 * igual. Dos filas con la misma destinación (dos pedidos) van a la misma hoja.
 */
public final class HojasPorDestinacion {

    private static final String AMI = "AMI";

    private HojasPorDestinacion() {
    }

    public static boolean seSeparan(String cliente) {
        return AMI.equals(cliente);
    }

    /** Las hojas que salen de lo tecleado, en el orden de la tabla; nunca vacía. */
    public static List<DatosHojaEmbalaje> de(DatosHojaEmbalaje datos) {
        Map<String, List<DestinacionHoja>> porDestino = new LinkedHashMap<>();
        for (DestinacionHoja fila : datos.destinaciones()) {
            porDestino.computeIfAbsent(RepartoCajas.normalizar(fila.destino()), d -> new ArrayList<>()).add(fila);
        }
        if (!seSeparan(datos.cliente()) || porDestino.size() < 2) {
            return List.of(datos);
        }
        return porDestino.entrySet().stream()
                .map(e -> datos.conDestinaciones(e.getValue(), repartoDe(datos.repartoCajas(), e.getKey())))
                .toList();
    }

    /** Las líneas del reparto que van a ese destino. Llega ya comprobado: todas tienen el formato. */
    private static String repartoDe(String reparto, String destino) {
        return String.join("\n", reparto.lines().filter(linea -> {
            Matcher partes = RepartoCajas.LINEA.matcher(linea.replace('\u00A0', ' '));
            return partes.matches() && RepartoCajas.normalizar(partes.group(4)).equals(destino);
        }).toList());
    }
}
