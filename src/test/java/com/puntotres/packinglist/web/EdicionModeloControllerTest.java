package com.puntotres.packinglist.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.service.Documentos;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.FicheroExcel;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos;
import com.puntotres.packinglist.service.catalogo.FotosCatalogo;

/**
 * «Editar» en el catálogo por sus rutas: el lápiz abre la página, el panel habla con la base de la
 * edición y «Guardar cambios» escribe y vuelve al catálogo. Las reglas de qué se escribe y qué se
 * borra están en EdicionModeloTest; aquí, que las rutas las encadenen y que la sesión guarde la
 * edición. Referencias EDW…, propias de esta clase.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EdicionModeloControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private CatalogoModelos catalogo;
    @Autowired
    private FotosCatalogo fotosCatalogo;
    @Autowired
    private Documentos documentos;
    @Autowired
    private ArchivoTemporadas temporadas;

    private static byte[] jpeg() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(30, 20, BufferedImage.TYPE_INT_RGB), "jpg", salida);
        return salida.toByteArray();
    }

    private static String base(Long id) {
        return "/catalogo/modelos/" + id + "/edicion";
    }

    /** Abre la edición como el lápiz del catálogo y devuelve el estado que pinta la página. */
    private JsonNode abrir(MockHttpSession sesion, Long id, Long temporada) throws Exception {
        var peticion = get("/catalogo/modelos/" + id + "/editar").session(sesion);
        if (temporada != null) {
            peticion = peticion.param("temporada", String.valueOf(temporada));
        }
        mvc.perform(peticion).andExpect(redirectedUrl(base(id)));
        mvc.perform(get(base(id)).session(sesion))
                .andExpect(status().isOk())
                .andExpect(view().name("catalogo-editar-modelo"))
                .andExpect(content().string(containsString("data-modo=\"edicion\"")))
                .andExpect(content().string(containsString("data-base=\"" + base(id) + "\"")));
        String estado = mvc.perform(get(base(id) + "/estado").session(sesion))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(estado);
    }

    /** El panel tal como lo manda la pantalla, sacado del estado (que ya tiene la misma forma). */
    private ObjectNode panel(JsonNode modelo) {
        ObjectNode panel = json.createObjectNode();
        for (String campo : new String[] {"cliente", "codigo", "nombrePrototipo", "temporadaId", "nombre", "tipo",
                "etapa", "temporadas"}) {
            panel.set(campo, modelo.get(campo));
        }
        ArrayNode pieles = panel.putArray("pieles");
        modelo.get("pieles").forEach(piel -> {
            ObjectNode copia = pieles.addObject();
            for (String campo : new String[] {"referencia", "nombrePiel", "forro", "combinaciones", "medidaCaja",
                    "unidadesPorCaja", "pesoNetoUnidadKg"}) {
                copia.set(campo, piel.get(campo));
            }
            ArrayNode colores = copia.putArray("colores");
            piel.get("colores").forEach(color -> {
                ObjectNode c = colores.addObject();
                for (String campo : new String[] {"codigo", "descripcion", "colorPiel", "colorForro",
                        "coloresCombinacion"}) {
                    c.set(campo, color.get(campo));
                }
            });
        });
        ArrayNode fotos = panel.putArray("fotos");
        modelo.get("fotos").forEach(foto -> fotos.addObject()
                .put("id", foto.get("id").asText()).put("seleccionada", foto.get("seleccionada").asBoolean()));
        panel.putArray("documentosQuitados");
        return panel;
    }

    @Test
    void elCatalogoPintaElLapizYLaPapeleraEnLugarDelBotonDeTexto() throws Exception {
        Long id = catalogo.asegurarModelo("AMI", "EDW100", "BOLSO EDW100").getId();
        catalogo.asegurarArticulo("AMI", "EDW100.AL8001");

        mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/catalogo/modelos/" + id + "/editar\"")))
                .andExpect(content().string(containsString("boton-icono boton-borrar")))
                .andExpect(content().string(containsString("data-col=\"accionesModelo\"")))
                .andExpect(content().string(not(containsString(">Borrar modelo<"))));
    }

    @Test
    void abrirCambiarYGuardarVuelveAlCatalogoConLoCambiado() throws Exception {
        Long temporada = temporadas.guardar(null, "AMI", "EDW TEMP 1", (FicheroExcel) null, null).getId();
        Long id = catalogo.asegurarModelo("AMI", "EDW110", "BOLSO EDW110").getId();
        catalogo.asegurarArticulo("AMI", "EDW110.AL8001");
        catalogo.vincularTemporada(id, temporada);
        fotosCatalogo.guardar(id, "una.jpg", jpeg());
        fotosCatalogo.guardar(id, "otra.jpg", jpeg());
        Long documento = documentos.guardar(id, "ficha.pdf", "application/pdf", "%PDF-1.4".getBytes(), null).id();
        MockHttpSession sesion = new MockHttpSession();

        JsonNode estado = abrir(sesion, id, temporada);
        JsonNode modelo = estado.get("modelos").get(0);
        assertTrue(modelo.get("edicion").asBoolean());
        assertEquals(id.longValue(), modelo.get("modeloId").asLong());
        assertEquals(1, modelo.get("documentos").size());

        // Nombre nuevo, la segunda foto fuera y el documento quitado.
        ObjectNode cambios = panel(modelo);
        cambios.put("nombre", "Bolso EDW110 Nuevo");
        ((ObjectNode) cambios.get("fotos").get(1)).put("seleccionada", false);
        ((ArrayNode) cambios.get("documentosQuitados")).add(documento);
        mvc.perform(put(base(id) + "/modelos/" + modelo.get("id").asInt()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cambios)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelo.nombre").value("Bolso EDW110 Nuevo"))
                .andExpect(jsonPath("$.modelo.quitados.length()").value(2));

        mvc.perform(post(base(id) + "/guardar").session(sesion))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI&temporada=" + temporada))
                .andExpect(flash().attribute("mensaje", containsString("EDW110")));

        assertEquals("Bolso EDW110 Nuevo", catalogo.modelo("AMI", "EDW110").orElseThrow().getNombre());
        assertEquals(1, fotosCatalogo.de(id).size());
        assertTrue(documentos.de(id).isEmpty());
        // Guardada, la edición sale de la sesión: volver a su página la abre de nuevo.
        mvc.perform(get(base(id) + "/estado").session(sesion)).andExpect(status().isGone());
    }

    @Test
    void cancelarNoGuardaNadaYVuelveAlCatalogo() throws Exception {
        Long id = catalogo.asegurarModelo("AMI", "EDW120", "BOLSO EDW120").getId();
        MockHttpSession sesion = new MockHttpSession();
        JsonNode modelo = abrir(sesion, id, null).get("modelos").get(0);
        ObjectNode cambios = panel(modelo);
        cambios.put("nombre", "NO SE GUARDA");
        mvc.perform(put(base(id) + "/modelos/" + modelo.get("id").asInt()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cambios)))
                .andExpect(status().isOk());

        mvc.perform(post(base(id) + "/descartar").session(sesion))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"));

        assertEquals("BOLSO EDW120", catalogo.modelo("AMI", "EDW120").orElseThrow().getNombre());
        mvc.perform(get(base(id) + "/estado").session(sesion)).andExpect(status().isGone())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void sinNombreNoSeGuardaYSeVuelveALaEdicionConElMotivo() throws Exception {
        Long id = catalogo.asegurarModelo("AMI", "EDW130", "BOLSO EDW130").getId();
        MockHttpSession sesion = new MockHttpSession();
        JsonNode modelo = abrir(sesion, id, null).get("modelos").get(0);
        ObjectNode cambios = panel(modelo);
        cambios.put("nombre", "");
        mvc.perform(put(base(id) + "/modelos/" + modelo.get("id").asInt()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cambios)))
                .andExpect(status().isOk());

        mvc.perform(post(base(id) + "/guardar").session(sesion))
                .andExpect(redirectedUrl(base(id)))
                .andExpect(flash().attribute("mensajeError", containsString("Todavía no se puede guardar")));

        assertEquals("BOLSO EDW130", catalogo.modelo("AMI", "EDW130").orElseThrow().getNombre());
        mvc.perform(get(base(id) + "/estado").session(sesion)).andExpect(status().isOk());
    }

    @Test
    void unModeloQueYaNoEstaVuelveAlCatalogoConError() throws Exception {
        mvc.perform(get("/catalogo/modelos/987654321/editar"))
                .andExpect(redirectedUrl("/catalogo"))
                .andExpect(flash().attribute("mensajeError", containsString("ya no está")));
    }

    @Test
    void laPaginaSinEdicionEnLaSesionLaVuelveAAbrir() throws Exception {
        Long id = catalogo.asegurarModelo("AMI", "EDW140", "BOLSO EDW140").getId();
        mvc.perform(get(base(id))).andExpect(redirectedUrl("/catalogo/modelos/" + id + "/editar"));
    }

    @Test
    void soloSeSirvenLosDocumentosDeEseModelo() throws Exception {
        Long id = catalogo.asegurarModelo("AMI", "EDW150", "BOLSO EDW150").getId();
        Long otro = catalogo.asegurarModelo("AMI", "EDW151", "BOLSO EDW151").getId();
        Long suyo = documentos.guardar(id, "suyo.pdf", "application/pdf", "%PDF-1.4".getBytes(), null).id();
        Long ajeno = documentos.guardar(otro, "ajeno.pdf", "application/pdf", "%PDF-1.4".getBytes(), null).id();

        mvc.perform(get(base(id) + "/documentos/" + suyo)).andExpect(status().isOk());
        mvc.perform(get(base(id) + "/documentos/" + ajeno)).andExpect(status().isNotFound());
    }

    @Test
    void dosEdicionesALaVezNoSePisan() throws Exception {
        Long uno = catalogo.asegurarModelo("AMI", "EDW160", "BOLSO EDW160").getId();
        Long dos = catalogo.asegurarModelo("AMI", "EDW161", "BOLSO EDW161").getId();
        MockHttpSession sesion = new MockHttpSession();
        abrir(sesion, uno, null);
        abrir(sesion, dos, null);

        mvc.perform(get(base(uno) + "/estado").session(sesion))
                .andExpect(jsonPath("$.modelos[0].codigo").value("EDW160"));
        mvc.perform(get(base(dos) + "/estado").session(sesion))
                .andExpect(jsonPath("$.modelos[0].codigo").value("EDW161"));
    }
}
