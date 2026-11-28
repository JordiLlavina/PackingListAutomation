package com.puntotres.packinglist.propuestas.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.puntotres.packinglist.propuestas.TipoFalso;
import com.puntotres.packinglist.propuestas.ia.AjustesIa.CosteModelo;
import com.puntotres.packinglist.propuestas.ia.AjustesIa.FilaAjuste;
import com.puntotres.packinglist.propuestas.persistence.AjusteModeloIa;
import com.puntotres.packinglist.propuestas.persistence.AjusteModeloIaRepository;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.PasoIa;

/**
 * El modelo de cada lectura y lo que cuesta. La lista de modelos y sus
 * precios son los de este test (un contexto propio, con su base): los del yml
 * cambian y ningún test los fija.
 */
@SpringBootTest(properties = {
        "propuestas.modelo-por-defecto=m-caro",
        "propuestas.modelos[0].id=m-caro",
        "propuestas.modelos[0].nombre=Caro",
        "propuestas.modelos[0].entrada=4",
        "propuestas.modelos[0].salida=20",
        "propuestas.modelos[1].id=m-barato",
        "propuestas.modelos[1].nombre=Barato",
        "propuestas.modelos[1].entrada=1",
        "propuestas.modelos[1].salida=5",
        "propuestas.referencia.CLASIFICAR.entrada=10000",
        "propuestas.referencia.CLASIFICAR.salida=100",
        "propuestas.referencia.EXTRAER.entrada=25000",
        "propuestas.referencia.EXTRAER.salida=3000"
})
class AjustesIaTest {

    @TestConfiguration
    static class Tipos {

        @Bean
        TipoFalso tipoDeAjustes() {
            return new TipoFalso("AJUSTE_F", "ajuste de prueba");
        }
    }

    @Autowired
    private AjustesIa ajustes;

    @Autowired
    private AjusteModeloIaRepository guardados;

    @Autowired
    private LlamadaIaRepository llamadas;

    @Autowired
    private EntradaPropuestaRepository entradas;

    @Test
    void sinAjusteValeElModeloPorDefectoYCambiarloPersiste() {
        assertEquals("m-caro", ajustes.modeloPara(AjustesIa.CLASIFICAR));

        ajustes.cambiar(AjustesIa.CLASIFICAR, "m-barato");

        assertEquals("m-barato", ajustes.modeloPara(AjustesIa.CLASIFICAR));
        assertEquals("m-caro", ajustes.modeloPara("AJUSTE_F"), "cada lectura tiene su ajuste");
        ajustes.cambiar(AjustesIa.CLASIFICAR, "m-caro");
    }

    @Test
    void soloSeAdmiteUnModeloDeLaListaYUnaLecturaQueExista() {
        assertThrows(IllegalArgumentException.class, () -> ajustes.cambiar("AJUSTE_F", "claude-de-otra-lista"));
        assertThrows(IllegalArgumentException.class, () -> ajustes.cambiar("NO_ES_UN_TIPO", "m-barato"));
        assertEquals("m-caro", ajustes.modeloPara("AJUSTE_F"), "un cambio rechazado no deja nada guardado");
    }

    @Test
    void unAjusteCuyoModeloYaNoEstaEnLaListaCaeAlDePorDefecto() {
        guardados.save(new AjusteModeloIa("AJUSTE_VIEJO", "m-retirado"));

        assertEquals("m-caro", ajustes.modeloPara("AJUSTE_VIEJO"));
    }

    @Test
    void elCosteEsEstimadoHastaQueHayLecturasYLasPruebasNoCuentan() {
        FilaAjuste antes = fila("AJUSTE_F");
        assertEquals("Falso AJUSTE_F", antes.nombre());
        assertEquals(0.16, coste(antes, "m-caro").estimado(), 1e-9, "25.000 × 4 + 3.000 × 20, por millón");
        assertEquals(0.04, coste(antes, "m-barato").estimado(), 1e-9);
        assertNull(coste(antes, "m-caro").medido(), "sin lecturas no hay nada medido");
        assertEquals(0, coste(antes, "m-caro").lecturas());

        Long entrada = entradas.save(new EntradaPropuesta(CanalEntrada.FICHERO, null, null, null, null, null, null,
                null)).getId();
        llamadas.save(new LlamadaIa(entrada, PasoIa.EXTRAER, "AJUSTE_F", "m-caro", 10_000, 1_000, 0, 0, 8));
        llamadas.save(new LlamadaIa(entrada, PasoIa.EXTRAER, "AJUSTE_F", "m-caro", 20_000, 3_000, 0, 0, 12));
        llamadas.save(new LlamadaIa(entrada, PasoIa.EXTRAER, "AJUSTE_F", "m-caro", 900_000, 90_000, 0, 0, 99)
                .dePrueba("prueba-1", "{}", null));
        llamadas.save(new LlamadaIa(entrada, PasoIa.CLASIFICAR, null, "m-caro", 500_000, 0, 0, 0, 50));

        CosteModelo despues = coste(fila("AJUSTE_F"), "m-caro");
        assertEquals(2, despues.lecturas(), "ni la prueba ni la clasificación son lecturas de este tipo");
        assertEquals(0.10, despues.medido(), 1e-9, "la media de 0,06 y 0,14");
        assertEquals(10.0, despues.segundosMedios(), 1e-9);

        FilaAjuste clasificar = fila(AjustesIa.CLASIFICAR);
        assertEquals("Clasificar el tipo", clasificar.nombre());
        assertEquals(0.042, coste(clasificar, "m-caro").estimado(), 1e-9, "10.000 × 4 + 100 × 20, por millón");
        assertEquals(1, coste(clasificar, "m-caro").lecturas());
    }

    private FilaAjuste fila(String clave) {
        List<FilaAjuste> filas = ajustes.filas();
        assertEquals(AjustesIa.CLASIFICAR, filas.get(0).clave(), "clasificar va la primera");
        return filas.stream().filter(fila -> fila.clave().equals(clave)).findFirst().orElseThrow();
    }

    private static CosteModelo coste(FilaAjuste fila, String modelo) {
        return fila.costes().stream().filter(coste -> coste.modeloId().equals(modelo)).findFirst().orElseThrow();
    }
}
