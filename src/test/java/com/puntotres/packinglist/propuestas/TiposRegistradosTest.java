package com.puntotres.packinglist.propuestas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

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
}
