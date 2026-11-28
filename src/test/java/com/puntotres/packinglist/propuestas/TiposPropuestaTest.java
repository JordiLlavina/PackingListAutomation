package com.puntotres.packinglist.propuestas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/** El registro de los tipos de propuesta: cómo se encuentran y qué no puede repetirse. */
class TiposPropuestaTest {

    private final TipoFalso piel = new TipoFalso("PIEL_F", "piel", "Ficha Técnica de piel");
    private final TipoFalso prototipo = new TipoFalso("PROTO_F", "prototipo");
    private final TiposPropuesta tipos = new TiposPropuesta(List.of(piel, prototipo));

    @Test
    void seEncuentranPorClaveYPorPalabraClaveSinAcentosNiMayusculas() {
        assertEquals(List.of("PIEL_F", "PROTO_F"), tipos.todos().stream().map(TipoPropuesta::clave).toList());
        assertEquals(piel, tipos.porClave("PIEL_F").orElseThrow());
        assertTrue(tipos.porClave("OTRO").isEmpty());
        assertTrue(tipos.porClave(null).isEmpty());

        assertEquals(piel, tipos.porPalabraClave(" FICHA tecnica DE piel. ").orElseThrow());
        assertEquals(prototipo, tipos.porPalabraClave("Prototipo").orElseThrow());
        assertTrue(tipos.porPalabraClave("piel de cabra para AMI").isEmpty(),
                "la línea tiene que SER la palabra clave, no contenerla");
        assertTrue(tipos.porPalabraClave("").isEmpty());
    }

    @Test
    void dosTiposNoCompartenClaveNiPalabraClave() {
        assertThrows(IllegalStateException.class,
                () -> new TiposPropuesta(List.of(piel, new TipoFalso("PIEL_F", "otra"))));
        assertThrows(IllegalStateException.class,
                () -> new TiposPropuesta(List.of(piel, new TipoFalso("OTRO_F", "PIEL"))));
    }
}
