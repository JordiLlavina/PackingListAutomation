package com.puntotres.packinglist.propuestas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.puntotres.packinglist.propuestas.modelos.TipoModeloNuevo;
import com.puntotres.packinglist.propuestas.modelos.TipoOrdenTaller;
import com.puntotres.packinglist.propuestas.modelos.TipoPrototipo;
import com.puntotres.packinglist.propuestas.pieles.TipoFichaPiel;

/**
 * Los tipos de propuesta, por el contenedor de verdad. Un tipo sin su
 * anotación de bean compila, pasa sus tests unitarios y no existe en la
 * aplicación: solo un test que pregunta al registro lo ve (es lo que le pasó
 * a {@code ObjetivosPedidoApc} en la entrada por taller).
 */
@SpringBootTest
class TiposRegistradosTest {

    @Autowired
    private TiposPropuesta tipos;

    @Test
    void laFichaDePielEstaRegistradaConSusPalabrasClave() {
        assertTrue(tipos.porClave(TipoFichaPiel.CLAVE).isPresent(), "falta el tipo ficha de piel");
        assertEquals(TipoFichaPiel.CLAVE, tipos.porPalabraClave("Piel").orElseThrow().clave());
        assertEquals(TipoFichaPiel.CLAVE, tipos.porPalabraClave("Ficha técnica de piel").orElseThrow().clave());
    }

    @Test
    void losTiposDeLaAppDeModelosEstanRegistradosYSeAceptanConUsuario() {
        assertEquals(TipoPrototipo.CLAVE, tipos.porPalabraClave("Prototipo").orElseThrow().clave());
        assertEquals(TipoModeloNuevo.CLAVE, tipos.porPalabraClave("modelo nuevo").orElseThrow().clave());
        assertEquals(TipoOrdenTaller.CLAVE, tipos.porPalabraClave("Orden a Bachir").orElseThrow().clave());
        for (String clave : java.util.List.of(TipoPrototipo.CLAVE, TipoModeloNuevo.CLAVE, TipoOrdenTaller.CLAVE)) {
            assertTrue(tipos.porClave(clave).orElseThrow().exigeUsuario(), clave + " se acepta en /app, con usuario");
        }
        assertTrue(!tipos.porClave(TipoFichaPiel.CLAVE).orElseThrow().exigeUsuario(),
                "la ficha de piel sigue aceptándose en la pantalla del menú");
    }

    @Test
    void laOrdenDirectaTieneSuFraseYNoSeConfundeConLaPropuesta() {
        assertEquals(TipoOrdenTaller.CLAVE,
                tipos.porPalabraClaveDirecta("Orden directa a Bachir.").orElseThrow().clave());
        assertTrue(tipos.porPalabraClaveDirecta("orden a bachir").isEmpty(), "pedir una orden no es pedirla directa");
        assertTrue(tipos.porPalabraClave("orden directa").isEmpty());
        assertTrue(tipos.porPalabraClaveDirecta("piel").isEmpty(), "ningún otro tipo se envía sin revisar");
    }
}
