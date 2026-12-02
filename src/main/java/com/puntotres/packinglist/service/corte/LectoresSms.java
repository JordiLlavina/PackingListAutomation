package com.puntotres.packinglist.service.corte;

import java.io.IOException;
import java.util.Map;

/**
 * Los clientes cuyo excel de pedido de SMS se sabe leer sin IA, y con qué
 * lector: APC ({@link ApcSmsExcel}, una fila por referencia y color) y AMI
 * ({@link AmiSmsExcel}, una cuadrícula de modelos por tejido y color). Lo
 * usan las hojas de corte de SMS y la carga de modelos con origen SMS; los
 * demás clientes van por la IA ({@link LectorSmsIa}).
 */
public final class LectoresSms {

    private interface Lector {
        ApcSmsExcel.Lectura leer(byte[] excel, ClienteCorte cliente) throws IOException;
    }

    private static final Map<String, Lector> POR_CLIENTE = Map.of(
            "APC", ApcSmsExcel::leer,
            "AMI", AmiSmsExcel::leer);

    private LectoresSms() {
    }

    public static boolean tieneLector(String claveCliente) {
        return claveCliente != null && POR_CLIENTE.containsKey(claveCliente);
    }

    /**
     * Lanza IllegalArgumentException si el cliente no tiene lector o el
     * fichero no es su excel de SMS.
     */
    public static ApcSmsExcel.Lectura leer(String claveCliente, byte[] excel, ClienteCorte cliente)
            throws IOException {
        Lector lector = claveCliente == null ? null : POR_CLIENTE.get(claveCliente);
        if (lector == null) {
            throw new IllegalArgumentException("el excel de SMS de " + claveCliente + " no tiene lector propio");
        }
        return lector.leer(excel, cliente);
    }
}
