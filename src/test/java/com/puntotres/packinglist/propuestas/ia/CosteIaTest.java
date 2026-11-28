package com.puntotres.packinglist.propuestas.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;

/**
 * El importe de una llamada sale de sus tokens y de los precios del modelo.
 * Los precios son los de este test, nunca los del yml: allí cambian.
 */
class CosteIaTest {

    @Test
    void elImporteEsTokensPorPrecioPorMillon() {
        ModeloIa modelo = modelo(4.0, 20.0, 0.4, 5.0);

        assertEquals(0.16, CosteIa.importe(modelo, new Uso(25_000, 3_000, 0, 0, 0)), 1e-9);
        assertEquals(0.164, CosteIa.importe(modelo, new Uso(25_000, 3_000, 10_000, 0, 0)), 1e-9,
                "lo leído de caché se cobra a su precio, aparte de la entrada");
        assertEquals(0.17, CosteIa.importe(modelo, new Uso(25_000, 3_000, 0, 2_000, 0)), 1e-9,
                "y lo escrito en caché al suyo");
    }

    @Test
    void sinPreciosDeCacheSeTomanLosDeLaEntrada() {
        ModeloIa modelo = new ModeloIa();
        modelo.setEntrada(2.0);
        modelo.setSalida(10.0);

        assertEquals(0.2, modelo.getCacheLectura(), 1e-9, "la décima parte");
        assertEquals(2.5, modelo.getCacheEscritura(), 1e-9, "con su recargo del 25 %");
    }

    private static ModeloIa modelo(double entrada, double salida, double cacheLectura, double cacheEscritura) {
        ModeloIa modelo = new ModeloIa();
        modelo.setId("m-test");
        modelo.setEntrada(entrada);
        modelo.setSalida(salida);
        modelo.setCacheLectura(cacheLectura);
        modelo.setCacheEscritura(cacheEscritura);
        return modelo;
    }
}
