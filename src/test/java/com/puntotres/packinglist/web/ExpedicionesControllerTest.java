package com.puntotres.packinglist.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.puntotres.packinglist.config.ExpedicionesProperties;
import com.puntotres.packinglist.persistence.ArticuloErp;
import com.puntotres.packinglist.persistence.ArticuloErpRepository;
import com.puntotres.packinglist.service.expediciones.ConexionMagaprod;
import com.puntotres.packinglist.service.expediciones.ExcelArticulosDePrueba;
import com.puntotres.packinglist.service.expediciones.FabricaConexionesMagaprod;
import com.puntotres.packinglist.service.expediciones.TransporteFalso;

/**
 * La pantalla /expediciones y su API JSON, con el programa del ERP de
 * mentira ({@link TransporteFalso}): rutas, sesión, errores con su motivo,
 * importación del excel de artículos y lo que se aprende del ERP.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExpedicionesControllerTest {

    /** El ERP de mentira del test que corre: la fábrica de abajo lo usa para cada conexión nueva. */
    static TransporteFalso erp;

    @TestConfiguration
    static class ErpFalso {
        @Bean
        @Primary
        FabricaConexionesMagaprod fabricaFalsa(ExpedicionesProperties propiedades) {
            return new FabricaConexionesMagaprod(propiedades) {
                @Override
                public ConexionMagaprod nueva() {
                    return new ConexionMagaprod(erp, URI.create("http://erp:8080/wicketmagaprod/wicketmagaprod/"));
                }
            };
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ArticuloErpRepository articulos;

    private final MockHttpSession sesion = new MockHttpSession();

    @BeforeEach
    void erpNuevo() {
        erp = new TransporteFalso();
    }

    private MockHttpServletRequestBuilder json(String ruta, String cuerpo) {
        return post("/expediciones/api" + ruta).session(sesion).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private void hastaLaCaja() throws Exception {
        erp.pagina("login.html").pagina("menu.html");
        mvc.perform(json("/entrar", "{\"usuario\":\"1\",\"password\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conectado").value(true))
                .andExpect(jsonPath("$.usuario").value("1"));

        erp.pagina("entrega-exp-sin-expedicion.html").pagina("sel-expedicio.html").pagina("caixes.html");
        mvc.perform(json("/expedicion", "{\"numero\":1532}"))
                .andExpect(status().isOk())
                // Las más usadas (de las que trae la página, 35x35x30 y 60x40x40) delante y marcadas.
                .andExpect(jsonPath("$.tipos[0].nombre").value("35 x 35 x 30"))
                .andExpect(jsonPath("$.tipos[0].masUsada").value(true))
                .andExpect(jsonPath("$.tipos[1].nombre").value("60 x 40 x 40"))
                .andExpect(jsonPath("$.tipos[1].masUsada").value(true))
                .andExpect(jsonPath("$.tipos[2].nombre").value("35 x 35 x 13,3"))
                .andExpect(jsonPath("$.tipos[2].masUsada").value(false))
                .andExpect(jsonPath("$.tipoPropuesto").value("26"))
                .andExpect(jsonPath("$.cajaPropuesta").value(6))
                .andExpect(jsonPath("$.estado.expedicion").value(1532));

        erp.pagina("entrega-exp-con-lineas.html");
        mvc.perform(json("/caja", "{\"tipo\":\"4\",\"numero\":7,\"palet\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caja.numero").value(7))
                .andExpect(jsonPath("$.caja.tipoNombre").value("60 x 40 x 40"))
                .andExpect(jsonPath("$.erp.expedicion").value(1532));
    }

    @Test
    void laPantallaYLaDeArticulosSeAbren() throws Exception {
        mvc.perform(get("/expediciones")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Expedicions al taller")))
                .andExpect(content().string(containsString("/expediciones/api")));
        mvc.perform(get("/expediciones/articulos")).andExpect(status().isOk())
                .andExpect(content().string(containsString("CODI")));
        mvc.perform(get("/menu")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/expediciones\"")));
    }

    @Test
    void sinEntrarLaApiDiceQueHayQueEntrar() throws Exception {
        mvc.perform(get("/expediciones/api/estado").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conectado").value(false));
        mvc.perform(json("/articulo/consultar", "{\"codigo\":\"F-PD1507\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("SESION"));
    }

    @Test
    void elRecorridoEnteroGrabaUnaLinea() throws Exception {
        hastaLaCaja();

        erp.pagina("entrada-article.html");
        mvc.perform(json("/articulo/consultar", "{\"codigo\":\"F-PD1507\",\"forzar\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("F-PD1507"))
                .andExpect(jsonPath("$.descripcion").value("PIQUETE D 18883/15 /LAITON VIBRE"))
                .andExpect(jsonPath("$.cantidadPropuesta").value(12));

        erp.pagina("entrega-exp-con-lineas.html");
        mvc.perform(json("/articulo/confirmar", "{\"cantidad\":\"11,5\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lineas[0].codigo").value("F-PD1507"))
                .andExpect(jsonPath("$.estado.caja.numero").value(7));
        assertEquals("11,5", erp.ultimoPost().mapa().get("txQuantitat"));

        erp.pagina("consulta-articles.html").pagina("entrega-exp-con-lineas.html");
        mvc.perform(get("/expediciones/api/material").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").value("F-CI00"))
                .andExpect(jsonPath("$[0].pendiente").value(6.0));

        erp.pagina("consulta-entregues.html").pagina("entrega-exp-con-lineas.html");
        mvc.perform(get("/expediciones/api/contenido").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].caja").value(6))
                .andExpect(jsonPath("$[0].palet").value(1));
    }

    @Test
    void unaCantidadQueNoEsNumeroNoLlegaAlErp() throws Exception {
        hastaLaCaja();
        erp.pagina("entrada-article.html");
        mvc.perform(json("/articulo/consultar", "{\"codigo\":\"F-PD1507\"}")).andExpect(status().isOk());
        int posts = erp.posts().size();
        mvc.perform(json("/articulo/confirmar", "{\"cantidad\":\"doce\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("DATOS"));
        assertEquals(posts, erp.posts().size());
    }

    @Test
    void sinRespuestaAlGrabarSeAvisaDeQueNoSeSabe() throws Exception {
        hastaLaCaja();
        erp.pagina("entrada-article.html");
        mvc.perform(json("/articulo/consultar", "{\"codigo\":\"F-PD1507\"}")).andExpect(status().isOk());
        erp.fallarSiguientePost = new java.io.IOException("reset");
        mvc.perform(json("/articulo/confirmar", "{\"cantidad\":\"12\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.motivo").value("RESPUESTA_INCIERTA"));
    }

    @Test
    void importarElExcelLlenaElAutocompletadoYElCodigoSeEscribeComoEnElCatalogo() throws Exception {
        MockMultipartFile excel = new MockMultipartFile("excel", "articulos_ICSUITE.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ExcelArticulosDePrueba.generar());
        mvc.perform(multipart("/expediciones/articulos").file(excel))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/expediciones/articulos"))
                .andExpect(flash().attributeExists("resultado"));

        mvc.perform(get("/expediciones/api/articulos").param("q", "serafil").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", hasItem("R-HLA326")));

        hastaLaCaja();
        erp.pagina("entrada-article.html");
        mvc.perform(json("/articulo/consultar", "{\"codigo\":\"f-pd1507\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.denominacionCatalogo").value("PIQUETE D 18883/15 /LAITON VIBRE"));
        assertEquals("F-PD1507", erp.ultimoPost().mapa().get("txArticle"));
    }

    @Test
    void unArticuloQueNoEstabaSeAprendeDelErpSinPisarLoQueHabia() throws Exception {
        hastaLaCaja();
        erp.paginaHtml(TransporteFalso.leer("entrada-article.html").replace("F-PD1507", "ZEXP-APR01"));
        mvc.perform(json("/articulo/consultar", "{\"codigo\":\"ZEXP-APR01\"}")).andExpect(status().isOk());

        ArticuloErp aprendido = articulos.findById("ZEXP-APR01").orElseThrow();
        assertEquals(ArticuloErp.Origen.ERP, aprendido.getOrigen());
        assertEquals("PIQUETE D 18883/15 /LAITON VIBRE", aprendido.getDenominacion());

        mvc.perform(get("/expediciones/api/articulos").param("q", "zexp-apr").session(sesion))
                .andExpect(jsonPath("$[0].codigo").value("ZEXP-APR01"));
    }

    @Test
    void salirOlvidaLaConexion() throws Exception {
        erp.pagina("login.html").pagina("menu.html");
        mvc.perform(json("/entrar", "{\"usuario\":\"1\",\"password\":\"\"}")).andExpect(status().isOk());
        erp.pagina("login.html");
        mvc.perform(json("/salir", "")).andExpect(status().isOk()).andExpect(jsonPath("$.conectado").value(false));
    }
}
