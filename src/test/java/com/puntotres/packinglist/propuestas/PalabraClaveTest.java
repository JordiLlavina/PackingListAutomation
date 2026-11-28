package com.puntotres.packinglist.propuestas;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** La palabra clave que fija el tipo: se compara sin mayúsculas, acentos ni puntuación. */
class PalabraClaveTest {

    @Test
    void seComparaSinMayusculasAcentosNiPuntuacion() {
        assertEquals("ficha tecnica de piel", PalabraClave.normalizar("  Ficha Técnica de Piel: "));
        assertEquals("piel", PalabraClave.normalizar("¡PIEL!"));
        assertEquals("", PalabraClave.normalizar(null));
        assertEquals("", PalabraClave.normalizar(" .,; "));
    }

    @Test
    void laPrimeraLineaEsLaPrimeraNoVaciaYElRestoLoQueSigue() {
        String escrito = "\n\n  Piel \r\npara AMI, temporada SS27\n\ngracias\n";
        assertEquals("Piel", PalabraClave.primeraLinea(escrito));
        assertEquals("para AMI, temporada SS27\n\ngracias", PalabraClave.resto(escrito));
        assertEquals("", PalabraClave.primeraLinea(null));
        assertEquals("", PalabraClave.primeraLinea("  \n \n"));
        assertEquals("", PalabraClave.resto("solo una línea"));
    }
}
