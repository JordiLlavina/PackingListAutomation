package com.puntotres.packinglist.propuestas.ia;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;

import com.puntotres.packinglist.propuestas.persistence.ModeloIaDetectado;
import com.puntotres.packinglist.propuestas.persistence.ModeloIaDetectadoRepository;

/**
 * El aviso de modelos nuevos, con una lista de modelos de mentira en lugar de
 * la API. Lo que tiene que quedar claro: <b>avisa, no activa</b>. La lista de
 * modelos elegibles es la de este test (contexto propio).
 */
@SpringBootTest(properties = {
        "propuestas.modelo-por-defecto=mn-uno",
        "propuestas.modelos[0].id=mn-uno",
        "propuestas.modelos[0].nombre=Uno",
        "propuestas.modelos[0].entrada=4",
        "propuestas.modelos[0].salida=20",
        "propuestas.modelos[1].id=mn-dos",
        "propuestas.modelos[1].nombre=Dos",
        "propuestas.modelos[1].entrada=1",
        "propuestas.modelos[1].salida=5"
})
@AutoConfigureMockMvc
class ModelosNuevosTest {

    /** La API de mentira: lo que «ofrece» lo pone cada test. */
    static class CatalogoFalso implements CatalogoModelosApi {

        volatile List<ModeloApi> ofrecidos = List.of();
        volatile RuntimeException fallo;
        final AtomicInteger consultas = new AtomicInteger();

        @Override
        public boolean disponible() {
            return true;
        }

        @Override
        public List<ModeloApi> modelos() {
            consultas.incrementAndGet();
            if (fallo != null) {
                throw fallo;
            }
            return ofrecidos;
        }
    }

    @TestConfiguration
    static class Falsos {

        @Bean
        @Primary
        CatalogoFalso catalogoFalso() {
            return new CatalogoFalso();
        }
    }

    private static final ModeloApi UNO = new ModeloApi("mn-uno", "Uno", LocalDateTime.of(2026, 1, 10, 0, 0));
    private static final ModeloApi DOS = new ModeloApi("mn-dos", "Dos", LocalDateTime.of(2026, 3, 10, 0, 0));

    private static ModeloApi modelo(String id, String nombre, int mes) {
        return new ModeloApi(id, nombre, LocalDateTime.of(2026, mes, 20, 0, 0));
    }

    private record ModeloApi(String id, String nombre, LocalDateTime publicado) {

        CatalogoModelosApi.ModeloApi api() {
            return new CatalogoModelosApi.ModeloApi(id, nombre, publicado);
        }
    }

    @Autowired
    private ModelosNuevos modelosNuevos;

    @Autowired
    private CatalogoFalso catalogo;

    @Autowired
    private AjustesIa ajustes;

    @Autowired
    private ModeloIaDetectadoRepository detectados;

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void dePartida() {
        catalogo.fallo = null;
        catalogo.consultas.set(0);
        detectados.deleteAll();
        ofrece(UNO, DOS);
        modelosNuevos.revisar();
    }

    @Test
    void unModeloNuevoYMasRecienteSeAvisaUnaVezYNoEntraEnElDesplegable() throws Exception {
        ofrece(UNO, DOS, modelo("claude-nuevo-9", "Claude Nuevo 9", 6), modelo("claude-viejo-1", "Claude Viejo 1", 2));

        modelosNuevos.revisar();
        modelosNuevos.revisar();

        assertEquals(List.of("claude-nuevo-9"), modelosNuevos.porVer().stream().map(ModeloIaDetectado::getId).toList(),
                "el que es anterior a los que ya se usan no es una novedad");
        assertTrue(ajustes.filas().stream().flatMap(fila -> fila.costes().stream())
                .noneMatch(coste -> coste.modeloId().equals("claude-nuevo-9")), "avisar no es añadir a la lista");
        assertThrows(IllegalArgumentException.class, () -> ajustes.cambiar(AjustesIa.CLASIFICAR, "claude-nuevo-9"),
                "ni se puede elegir: no tiene precio ni se sabe si acepta la petición");

        mvc.perform(get("/propuestas/ajustes"))
                .andExpect(content().string(containsString("Hay un modelo nuevo en la API")))
                .andExpect(content().string(containsString("Claude Nuevo 9")))
                .andExpect(content().string(not(containsString("<option value=\"claude-nuevo-9\""))));

        mvc.perform(post("/propuestas/ajustes/modelo-visto").param("id", "claude-nuevo-9"))
                .andExpect(redirectedUrl("/propuestas/ajustes"));
        assertTrue(modelosNuevos.porVer().isEmpty());
        modelosNuevos.revisar();
        assertTrue(modelosNuevos.porVer().isEmpty(), "uno que ya se dio por visto no vuelve a avisar");
        mvc.perform(get("/propuestas/ajustes"))
                .andExpect(content().string(not(containsString("Hay un modelo nuevo en la API"))));
    }

    @Test
    void unModeloDeLaListaQueLaApiYaNoOfreceSeDice() throws Exception {
        ofrece(UNO);

        modelosNuevos.revisar();

        assertEquals(List.of("mn-dos"), modelosNuevos.desaparecidos());
        mvc.perform(get("/propuestas/ajustes"))
                .andExpect(content().string(containsString("la API ya no lo ofrece")))
                .andExpect(content().string(containsString("<strong>mn-dos</strong>")));
    }

    @Test
    void siLaConsultaFallaNoHayAvisoNiExcepcionYTodoSigueComoEstaba() {
        ofrece(UNO);
        modelosNuevos.revisar();
        catalogo.fallo = new IllegalStateException("La API no contesta");

        modelosNuevos.revisar();

        assertEquals(List.of("mn-dos"), modelosNuevos.desaparecidos(), "lo último que se supo sigue valiendo");
        assertTrue(modelosNuevos.porVer().isEmpty());
    }

    @Test
    void conLaConsultaApagadaLaTareaProgramadaNoPregunta() {
        int antes = catalogo.consultas.get();

        modelosNuevos.tarea();

        assertEquals(antes, catalogo.consultas.get(), "el perfil de los tests la tiene apagada: no sale de la máquina");
    }

    private void ofrece(ModeloApi... modelos) {
        catalogo.ofrecidos = List.of(modelos).stream().map(ModeloApi::api).toList();
    }
}
