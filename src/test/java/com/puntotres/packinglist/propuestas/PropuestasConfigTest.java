package com.puntotres.packinglist.propuestas;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.ia.LectorIaClaude;
import com.puntotres.packinglist.propuestas.ia.LectorIaDesactivado;

/** Lo accesorio arranca apagado si no hay con qué, y lo dice; nunca falla al arrancar. */
class PropuestasConfigTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void elLectorEsClaudeSoloConClaveYConLaLecturaActiva() {
        PropuestasProperties activa = new PropuestasProperties();

        LectorIa conClave = PropuestasConfig.lector(activa, mapper, nombre -> "clave-de-test");
        assertInstanceOf(LectorIaClaude.class, conClave);
        assertTrue(conClave.disponible());

        LectorIa sinClave = PropuestasConfig.lector(activa, mapper, nombre -> null);
        assertInstanceOf(LectorIaDesactivado.class, sinClave);
        assertFalse(sinClave.disponible());

        PropuestasProperties apagada = new PropuestasProperties();
        apagada.getIa().setActiva(false);
        assertInstanceOf(LectorIaDesactivado.class, PropuestasConfig.lector(apagada, mapper, nombre -> "clave"),
                "con la lectura apagada (el perfil de los tests) no se llama a Claude aunque haya clave");
    }
}
