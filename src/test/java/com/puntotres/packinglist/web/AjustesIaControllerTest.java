package com.puntotres.packinglist.web;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.InstruccionesIa;
import com.puntotres.packinglist.propuestas.pieles.TipoFichaPiel;

/**
 * La pantalla de ajustes de la IA. Los modelos son los de la lista
 * configurada, cogidos de ella y no escritos aquí: la lista y sus precios
 * cambian, y este test no tiene que enterarse.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AjustesIaControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AjustesIa ajustes;

    @Autowired
    private PropuestasProperties props;

    @Autowired
    private TipoFichaPiel tipoPiel;

    @Test
    void laPantallaTieneUnaFilaPorLecturaConTodosLosModelosYSuCoste() throws Exception {
        String html = mvc.perform(get("/propuestas/ajustes"))
                .andExpect(status().isOk())
                .andExpect(view().name("propuestas-ajustes"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(html.contains(">Clasificar el tipo</span>"), "clasificar tiene su propia fila");
        assertTrue(html.contains(">Ficha de piel</span>"), "y cada tipo registrado, la suya");
        assertTrue(html.contains("data-clave=\"CLASIFICAR\"") && html.contains("data-clave=\"FICHA_PIEL\""));
        for (ModeloIa modelo : props.getModelos()) {
            assertTrue(html.contains("<option value=\"" + modelo.getId() + "\""), modelo.getId());
        }
        assertTrue(html.contains("data-instrucciones=\"/propuestas/ajustes/instrucciones/FICHA_PIEL\""));
        assertTrue(html.contains("estimado"), "sin lecturas, el coste se rotula como estimado");
        assertTrue(html.matches("(?s).*src=\"/propuestas-ajustes-[0-9a-f]{32}\\.js\".*"));
    }

    @Test
    void elegirUnModeloDeLaListaPersisteYUnoDeFueraEsUn400() throws Exception {
        List<ModeloIa> lista = props.getModelos();
        String otro = lista.get(lista.size() - 1).getId();
        String antes = ajustes.modeloPara(TipoFichaPiel.CLAVE);
        try {
            mvc.perform(post("/propuestas/ajustes/modelo").param("clave", TipoFichaPiel.CLAVE).param("modelo", otro))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ok").value(true));
            assertEquals(otro, ajustes.modeloPara(TipoFichaPiel.CLAVE));
            assertEquals(props.getModeloPorDefecto(), ajustes.modeloPara(AjustesIa.CLASIFICAR),
                    "el ajuste de una lectura no toca el de otra");

            mvc.perform(post("/propuestas/ajustes/modelo").param("clave", TipoFichaPiel.CLAVE)
                            .param("modelo", "claude-que-no-esta-en-la-lista"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.ok").value(false))
                    .andExpect(jsonPath("$.mensaje").value(containsString("no está en la lista")));
            mvc.perform(post("/propuestas/ajustes/modelo").param("clave", "NO_ES_UNA_LECTURA").param("modelo", otro))
                    .andExpect(status().isBadRequest());
            assertEquals(otro, ajustes.modeloPara(TipoFichaPiel.CLAVE), "un cambio rechazado no toca lo guardado");
        } finally {
            ajustes.cambiar(TipoFichaPiel.CLAVE, antes);
        }
    }

    @Test
    void laVentanaEnsenaElTextoQueDeVerdadSeEnvia() throws Exception {
        mvc.perform(get("/propuestas/ajustes/instrucciones/FICHA_PIEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value(containsString("Ficha de piel")))
                .andExpect(jsonPath("$.secciones.length()").value(4))
                .andExpect(jsonPath("$.secciones[1].texto").value(tipoPiel.instrucciones().strip()))
                .andExpect(jsonPath("$.secciones[1].plegada").value(false))
                .andExpect(jsonPath("$.secciones[3].texto").value(tipoPiel.esquema().strip()))
                .andExpect(jsonPath("$.secciones[3].plegada").value(true));
        String comun = InstruccionesIa.sistemaExtraer(tipoPiel);
        mvc.perform(get("/propuestas/ajustes/instrucciones/FICHA_PIEL"))
                .andExpect(content().string(containsString("MATERIAL A LEER")));
        assertTrue(comun.contains("MATERIAL A LEER"));

        mvc.perform(get("/propuestas/ajustes/instrucciones/CLASIFICAR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secciones[1].texto").value(containsString("FICHA_PIEL")));
        mvc.perform(get("/propuestas/ajustes/instrucciones/NO_EXISTE")).andExpect(status().isNotFound());
    }

    @Test
    void losImportesSeEnsenanConLosDecimalesQueHacenFalta() {
        assertEquals("0,16 $", AjustesIaController.dolares(0.16));
        assertEquals("0,042 $", AjustesIaController.dolares(0.042));
        assertEquals("0,0014 $", AjustesIaController.dolares(0.0014));
    }
}
