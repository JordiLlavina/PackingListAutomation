package com.puntotres.packinglist.propuestas.pieles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Las conversiones de una ficha técnica de piel: solo de superficie a superficie. */
class ConversorUnidadesTest {

    @Test
    void laUnidadSeReconoceEscritaDeCualquierForma() {
        assertEquals("ft2", ConversorUnidades.unidad("Sq. Ft."));
        assertEquals("ft2", ConversorUnidades.unidad("pie²"));
        assertEquals("ft2", ConversorUnidades.unidad("SQFT"));
        assertEquals("m2", ConversorUnidades.unidad(" m² "));
        assertEquals("m2", ConversorUnidades.unidad("mq"));
        assertEquals("dm2", ConversorUnidades.unidad("dm²"));
        assertEquals("kg", ConversorUnidades.unidad("Kg."));
        assertEquals("piel", ConversorUnidades.unidad("pieles"));
        assertEquals("mm", ConversorUnidades.unidad("mm"));
        assertEquals("", ConversorUnidades.unidad("  "));
        assertEquals("", ConversorUnidades.unidad(null));
        assertEquals("otra", ConversorUnidades.unidad("yardas"));
    }

    @Test
    void laSuperficiePasaAMetrosCuadrados() {
        assertEquals(1.858, ConversorUnidades.superficieAM2(20, "sq ft").orElseThrow(), 0.001);
        assertEquals(1.5, ConversorUnidades.superficieAM2(150, "dm2").orElseThrow(), 1e-9);
        assertEquals(2.0, ConversorUnidades.superficieAM2(2, "m2").orElseThrow(), 1e-9);
        assertTrue(ConversorUnidades.superficieAM2(12, "pieles").isEmpty(), "una piel no es una superficie");
        assertTrue(ConversorUnidades.superficieAM2(12, "").isEmpty(), "sin unidad no se supone ninguna");
    }

    @Test
    void elPrecioPorSuperficiePasaAEurosPorMetroCuadrado() {
        assertEquals(48.44, ConversorUnidades.precioPorM2(4.5, "ft2").orElseThrow(), 0.005,
                "por pie cuadrado se multiplica: en un metro caben 10,7639 pies");
        assertEquals(35.0, ConversorUnidades.precioPorM2(0.35, "dm²").orElseThrow(), 1e-9);
        assertEquals(42.0, ConversorUnidades.precioPorM2(42, "m²").orElseThrow(), 1e-9);
        assertTrue(ConversorUnidades.precioPorM2(18, "kg").isEmpty(), "un precio por kilo no tiene conversión");
        assertTrue(ConversorUnidades.precioPorM2(90, "piel").isEmpty());
    }

    @Test
    void soloElEuroEsEuro() {
        assertTrue(ConversorUnidades.esEuro("EUR"));
        assertTrue(ConversorUnidades.esEuro("€"));
        assertTrue(ConversorUnidades.esEuro(""), "sin moneda escrita se entiende la de siempre");
        assertFalse(ConversorUnidades.esEuro("USD"));
        assertFalse(ConversorUnidades.esEuro("$"));
    }
}
