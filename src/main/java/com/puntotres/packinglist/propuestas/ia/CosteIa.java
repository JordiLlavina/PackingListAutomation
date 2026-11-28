package com.puntotres.packinglist.propuestas.ia;

import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;

/**
 * Lo que cuesta una llamada, en dólares: sus tokens por el precio del modelo.
 * Se calcula al enseñarlo y no se guarda: lo que se guarda son los tokens, y
 * los precios son los del yml en ese momento.
 */
public final class CosteIa {

    private static final double MILLON = 1_000_000.0;

    private CosteIa() {
    }

    public static double importe(ModeloIa modelo, Uso uso) {
        return (uso.entrada() * modelo.getEntrada()
                + uso.salida() * modelo.getSalida()
                + uso.cacheLeidos() * modelo.getCacheLectura()
                + uso.cacheEscritos() * modelo.getCacheEscritura()) / MILLON;
    }
}
