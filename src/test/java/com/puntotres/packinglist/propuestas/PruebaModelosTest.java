package com.puntotres.packinglist.propuestas;

import static com.puntotres.packinglist.propuestas.DoblesPropuestas.TIPO;
import static com.puntotres.packinglist.propuestas.DoblesPropuestas.pdf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.Propuestas.NuevaEntrada;
import com.puntotres.packinglist.propuestas.PruebaModelos.Columna;
import com.puntotres.packinglist.propuestas.PruebaModelos.FilaCampo;
import com.puntotres.packinglist.propuestas.PruebaModelos.ResultadoPrueba;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.LecturaFallida;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.PasoIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;

/**
 * La prueba de modelos: la misma entrada leída por varios modelos, lado a
 * lado. Con la IA de mentira; los modelos son los de la lista configurada,
 * cogidos de ella y no escritos aquí.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(DoblesPropuestas.class)
class PruebaModelosTest {

    @Autowired
    private PruebaModelos prueba;

    @Autowired
    private Propuestas servicio;

    @Autowired
    private ProcesadorEntradas procesador;

    @Autowired
    private LectorIaFalso ia;

    @Autowired
    private AjustesIa ajustes;

    @Autowired
    private PropuestasProperties props;

    @Autowired
    private LlamadaIaRepository llamadas;

    @Autowired
    private PropuestaIaRepository propuestas;

    @Autowired
    private MockMvc mvc;

    private String uno;
    private String otro;

    @BeforeEach
    void dePartida() {
        DoblesPropuestas.esperar(procesador);
        ia.reiniciar();
        uno = props.getModelos().get(0).getId();
        otro = props.getModelos().get(props.getModelos().size() - 1).getId();
    }

    @Test
    void dosModelosDanDosLlamadasDePruebaYNingunaPropuesta() {
        Long entrada = unaEntrada("para probar dos modelos");
        int propuestasAntes = propuestas.findByEntradaIdOrderById(entrada).size();
        long lecturasAntes = lecturasDe(TIPO, uno);
        ia.reiniciar();
        ia.extractorPorModelo = modelo -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \""
                + (modelo.equals(uno) ? "LEIDO POR UNO" : "LEIDO POR OTRO") + "\"}]}";

        String id = prueba.lanzar(TIPO, entrada, List.of(uno, otro));
        DoblesPropuestas.esperar(procesador);

        ResultadoPrueba resultado = prueba.resultado(id).orElseThrow();
        assertTrue(resultado.terminada());
        assertEquals(List.of(uno, otro), resultado.columnas().stream().map(Columna::modeloId).toList());
        assertTrue(resultado.columnas().stream().allMatch(columna -> columna.error() == null && !columna.pendiente()));
        assertTrue(resultado.columnas().get(0).medida().contains("tokens"), resultado.columnas().get(0).medida());
        FilaCampo nombre = fila(resultado, "Elemento 1 · nombre");
        assertEquals(List.of("LEIDO POR UNO", "LEIDO POR OTRO"), nombre.valores());
        assertTrue(nombre.distinto(), "lo que cada modelo saca distinto se marca");
        assertFalse(fila(resultado, "Elemento 1 · documentos").distinto(), "y lo que coincide, no");

        List<LlamadaIa> dePrueba = llamadas.findByPruebaIdOrderById(id);
        assertEquals(2, dePrueba.size());
        assertTrue(dePrueba.stream().allMatch(llamada -> llamada.isPrueba() && llamada.getPaso() == PasoIa.EXTRAER
                && llamada.getResultado().contains("LEIDO POR")));
        assertEquals(propuestasAntes, propuestas.findByEntradaIdOrderById(entrada).size(),
                "una prueba no crea ni cambia ninguna propuesta");
        assertEquals(lecturasAntes, lecturasDe(TIPO, uno), "ni cuenta como lectura en el coste medido");
    }

    @Test
    void unModeloQueFallaEnsenaSuErrorYElOtroSuResultado() {
        Long entrada = unaEntrada("para probar con un fallo");
        ia.reiniciar();
        ia.extractorPorModelo = modelo -> {
            if (modelo.equals(otro)) {
                throw LecturaFallida.definitiva("El servicio de IA ha rechazado la petición: thinking no admitido", null);
            }
            return "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"SOLO UNO\"}]}";
        };

        String id = prueba.lanzar(TIPO, entrada, List.of(uno, otro));
        DoblesPropuestas.esperar(procesador);

        ResultadoPrueba resultado = prueba.resultado(id).orElseThrow();
        assertTrue(resultado.terminada(), "el fallo de un modelo es un resultado, no el fin de la prueba");
        assertNull(resultado.columnas().get(0).error());
        assertTrue(resultado.columnas().get(1).error().contains("thinking no admitido"));
        FilaCampo nombre = fila(resultado, "Elemento 1 · nombre");
        assertEquals(List.of("SOLO UNO", ""), nombre.valores());
        assertFalse(nombre.distinto(), "un modelo que falló no hace distinto un campo");
    }

    @Test
    void tambienSePruebaLaClasificacion() {
        Long entrada = unaEntrada("para probar el clasificador");
        ia.reiniciar();
        ia.clasificador = material -> List.of(new com.puntotres.packinglist.propuestas.ia.Reparto(TIPO, List.of(1)));

        String id = prueba.lanzar(AjustesIa.CLASIFICAR, entrada, List.of(uno));
        DoblesPropuestas.esperar(procesador);

        ResultadoPrueba resultado = prueba.resultado(id).orElseThrow();
        assertEquals(List.of(TIPO), fila(resultado, "Reparto 1 · tipo").valores());
        assertEquals(PasoIa.CLASIFICAR, llamadas.findByPruebaIdOrderById(id).get(0).getPaso());
    }

    @Test
    void loQueNoSePuedeProbarSeRechazaSinGastarNada() {
        Long entrada = unaEntrada("para no probar");
        ia.reiniciar();

        assertThrows(IllegalArgumentException.class, () -> prueba.lanzar(TIPO, entrada, List.of("claude-de-fuera")));
        assertThrows(IllegalArgumentException.class, () -> prueba.lanzar(TIPO, entrada, List.of()));
        assertThrows(IllegalArgumentException.class, () -> prueba.lanzar(TIPO, -1L, List.of(uno)));
        assertThrows(IllegalArgumentException.class, () -> prueba.lanzar("NO_EXISTE", entrada, List.of(uno)));
        ia.disponible = false;
        assertThrows(IllegalArgumentException.class, () -> prueba.lanzar(TIPO, entrada, List.of(uno)));

        DoblesPropuestas.esperar(procesador);
        assertTrue(ia.llamadas.isEmpty());
        assertTrue(prueba.resultado("no-es-una-prueba").isEmpty());
    }

    @Test
    void elEstimadoEsLaSumaDeLoQueCostariaCadaModelo() {
        Double deUno = ajustes.estimado(uno, PasoIa.EXTRAER);
        Double deOtro = ajustes.estimado(otro, PasoIa.EXTRAER);
        assertNotNull(deUno);

        assertEquals(deUno + deOtro, prueba.estimado(TIPO, List.of(uno, otro)), 1e-12);
        assertNull(prueba.estimado(TIPO, List.of(uno, "claude-de-fuera")),
                "sin el precio de un modelo no se da un total que no es verdad");
    }

    @Test
    void laPantallaLaOfreceLaLanzaYEnsenaElResultado() throws Exception {
        Long entrada = unaEntrada("para probar desde la pantalla");
        ia.reiniciar();
        ia.extractorPorModelo = modelo -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"WEB\"}]}";

        mvc.perform(get("/propuestas/ajustes"))
                .andExpect(content().string(containsString("Probar modelos con una entrada ya recibida")))
                .andExpect(content().string(containsString("«para probar desde la pantalla»")))
                .andExpect(content().string(containsString("Probar (gasta API)")));
        mvc.perform(post("/propuestas/ajustes/prueba/estimar").param("clave", TIPO).param("modelos", uno))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.texto").value(containsString("$")));

        String respuesta = mvc.perform(post("/propuestas/ajustes/prueba").param("clave", TIPO)
                        .param("entrada", String.valueOf(entrada)).param("modelos", uno, otro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andReturn().getResponse().getContentAsString();
        String id = new ObjectMapper().readTree(respuesta).path("pruebaId").asText();
        DoblesPropuestas.esperar(procesador);

        mvc.perform(get("/propuestas/ajustes/prueba/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.terminada").value(true))
                .andExpect(jsonPath("$.columnas.length()").value(2))
                .andExpect(jsonPath("$.columnas[0].modeloId").value(uno))
                .andExpect(jsonPath("$.filas[?(@.campo == 'Elemento 1 · nombre')].distinto").value(false));
        mvc.perform(post("/propuestas/ajustes/prueba").param("clave", TIPO).param("entrada", String.valueOf(entrada))
                        .param("modelos", "claude-de-fuera"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(containsString("no está en la lista")));
        mvc.perform(get("/propuestas/ajustes/prueba/no-existe")).andExpect(status().isNotFound());
    }

    // --- Ayudas ---

    private Long unaEntrada(String asunto) {
        ia.reiniciar();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"ORIGINAL\"}]}";
        Long id = servicio.recibir(new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, asunto, null, null, TIPO,
                List.of(new Adjunto("ficha.pdf", "application/pdf", pdf(1)))));
        DoblesPropuestas.esperar(procesador);
        return id;
    }

    private long lecturasDe(String clave, String modelo) {
        return ajustes.filas().stream().filter(fila -> fila.clave().equals(clave)).findFirst().orElseThrow()
                .costes().stream().filter(coste -> coste.modeloId().equals(modelo)).findFirst().orElseThrow()
                .lecturas();
    }

    private static FilaCampo fila(ResultadoPrueba resultado, String campo) {
        return resultado.filas().stream().filter(fila -> fila.campo().equals(campo)).findFirst()
                .orElseThrow(() -> new AssertionError("No hay fila «" + campo + "» en " + resultado.filas()));
    }
}
