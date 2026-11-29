package com.puntotres.packinglist.propuestas.api;

import static com.puntotres.packinglist.modelos.ComoUsuario.comoUsuario;
import static com.puntotres.packinglist.modelos.ComoUsuario.usuarioDePrueba;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.persistence.ModificacionRepository;
import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.service.Modificaciones;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.persistence.TipoArticulo;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.mcp.TokensClaude;
import com.puntotres.packinglist.propuestas.modelos.QuienEs;
import com.puntotres.packinglist.propuestas.modelos.TipoModeloNuevo;
import com.puntotres.packinglist.propuestas.modelos.TipoOrdenTaller;
import com.puntotres.packinglist.propuestas.modelos.TipoPrototipo;
import com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;

/**
 * Las propuestas vistas desde {@code /app}: quién entra, qué se ve y que
 * aceptar escribe a nombre de quien tiene la sesión. Las propuestas se crean
 * ya leídas (como las manda una sesión de Claude), así que aquí no hay IA.
 * Los modelos de este test empiezan por {@code PA1}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PropuestasApiControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Propuestas propuestas;

    @Autowired
    private PropuestaIaRepository repositorio;

    @Autowired
    private ModeloRepository modelos;

    @Autowired
    private ModificacionRepository ordenes;

    @Autowired
    private Modificaciones modificaciones;

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private TokensClaude tokens;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void sinSesionNoSeEntraYElTallerTampoco() throws Exception {
        mvc.perform(get("/api/propuestas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/propuestas/resumen")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/propuestas").with(comoUsuario(usuarioDePrueba(usuarios, Rol.TALLER))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/propuestas/1/aceptar").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void laListaSoloTraeLosTiposDeLaAppConDeDondeVinieron() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long id = unModeloPropuesto("PA1-LISTA", marta);

        mvc.perform(get("/api/propuestas").with(comoUsuario(marta)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendientes[*].tipo", everyItem(in(List.of(TipoPrototipo.CLAVE,
                        TipoModeloNuevo.CLAVE, TipoOrdenTaller.CLAVE)))))
                .andExpect(jsonPath("$.pendientes[?(@.id==" + id + ")].canal").value("CLAUDE"))
                .andExpect(jsonPath("$.pendientes[?(@.id==" + id + ")].solicitante").value(marta.getNombre()))
                .andExpect(jsonPath("$.pendientes[?(@.id==" + id + ")].nombreTipo").value("Modelo nuevo"))
                .andExpect(jsonPath("$.pendientes[?(@.id==" + id + ")].estado").value("PENDIENTE"));
        mvc.perform(get("/api/propuestas/resumen").with(comoUsuario(marta)))
                .andExpect(jsonPath("$.pendientes", greaterThanOrEqualTo(1)));
    }

    @Test
    void elDetalleTraeLosDatosYLoQueLaPantallaNecesitaParaCorregirlos() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long id = unModeloPropuesto("PA1-DETALLE", marta);

        mvc.perform(get("/api/propuestas/" + id).with(comoUsuario(marta)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propuesta.id").value(id))
                .andExpect(jsonPath("$.datos.referencia").value("PA1-DETALLE"))
                .andExpect(jsonPath("$.datos.cliente").value("AMI"))
                .andExpect(jsonPath("$.datos.etapa").value("SMS"))
                .andExpect(jsonPath("$.opciones.clientes[*].clave", hasItem("AMI")))
                .andExpect(jsonPath("$.opciones.etapas[*].clave", hasItem("PROTOTIPO")))
                .andExpect(jsonPath("$.opciones.existente").doesNotExist())
                .andExpect(jsonPath("$.documentos").isArray());
        mvc.perform(get("/api/propuestas/99999999").with(comoUsuario(marta)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void aceptarDaDeAltaANombreDeQuienTieneLaSesion() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long id = unModeloPropuesto("PA1-ACEPTAR", marta);

        String respuesta = mvc.perform(multipart("/api/propuestas/" + id + "/aceptar")
                        .param("datos", "{\"nombre\": \"Bolso PA1\"}")
                        .with(comoUsuario(marta)).with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Modelo creado = modelos.findByClienteAndCodigo("AMI", "PA1-ACEPTAR").orElseThrow();
        assertEquals("/app/modelos/" + creado.getId(), mapper.readTree(respuesta).path("enlace").asText());
        assertEquals("Bolso PA1", creado.getNombre(), "lo corregido en la pantalla es lo que se guarda");
        PropuestaIa aceptada = repositorio.findById(id).orElseThrow();
        assertEquals(EstadoPropuesta.ACEPTADA, aceptada.getEstado());
        assertEquals(marta.getId(), aceptada.getResueltaPor());
        mvc.perform(get("/api/propuestas").with(comoUsuario(marta)))
                .andExpect(jsonPath("$.resueltas[?(@.id==" + id + ")].resueltaPor").value(marta.getNombre()))
                .andExpect(jsonPath("$.resueltas[?(@.id==" + id + ")].enlace").value("/app/modelos/"
                        + creado.getId()));

        mvc.perform(multipart("/api/propuestas/" + id + "/aceptar").with(comoUsuario(marta)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.recargar").value(true));
    }

    @Test
    void siElModeloSeCreaEntretantoNoSeEscribeYLoTecleadoSeGuarda() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long id = unModeloPropuesto("PA1-CHOQUE", marta);
        modelos.save(new Modelo("AMI", "PA1-CHOQUE", "El de otro", TipoArticulo.BOLSO));

        mvc.perform(multipart("/api/propuestas/" + id + "/aceptar")
                        .param("datos", "{\"nombre\": \"Lo tecleado\", \"modeloId\": null}")
                        .with(comoUsuario(marta)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.recargar").value(true))
                .andExpect(jsonPath("$.mensaje", containsString("ya existe AMI PA1-CHOQUE")));

        PropuestaIa sigue = repositorio.findById(id).orElseThrow();
        assertEquals(EstadoPropuesta.PENDIENTE, sigue.getEstado());
        assertTrue(sigue.getDatos().contains("Lo tecleado"), sigue.getDatos());
        assertEquals("El de otro", modelos.findByClienteAndCodigo("AMI", "PA1-CHOQUE").orElseThrow().getNombre());
        mvc.perform(get("/api/propuestas/" + id).with(comoUsuario(marta)))
                .andExpect(jsonPath("$.opciones.existente.texto", containsString("PA1-CHOQUE")));
    }

    @Test
    void unaOrdenSeAceptaConSuNotaDeVoz() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long modeloId = modelos.save(new Modelo("AMI", "PA1-ORDEN", "Bolso PA1", TipoArticulo.BOLSO)).getId();
        ObjectNode elemento = mapper.createObjectNode().put("cliente", "").put("modelo", "PA1-ORDEN")
                .put("titulo", "Asa más larga").put("texto", "Dos centímetros más.");
        elemento.putArray("documentos");
        elemento.putArray("razones");
        elemento.putArray("avisos");
        Long id = propuestas.proponer(TipoOrdenTaller.CLAVE, elemento, QuienEs.de(marta), "PA1 orden");

        mvc.perform(get("/api/propuestas/" + id).with(comoUsuario(marta)))
                .andExpect(jsonPath("$.datos.modeloId").value(modeloId))
                .andExpect(jsonPath("$.opciones.modelo.texto", containsString("PA1-ORDEN")))
                .andExpect(jsonPath("$.opciones.razones[*].clave", hasItem("FORNITURAS")))
                .andExpect(jsonPath("$.opciones.cola").isArray());
        mvc.perform(get("/api/propuestas/buscar-modelos").param("texto", "pa1-orden").with(comoUsuario(marta)))
                .andExpect(jsonPath("$[*].id", hasItem(modeloId.intValue())));

        String respuesta = mvc.perform(multipart("/api/propuestas/" + id + "/aceptar")
                        .file(new MockMultipartFile("nota", "nota-de-voz.webm", "audio/webm", new byte[] {1, 2, 3}))
                        .param("datos", "{\"razones\": [\"FORNITURAS\"]}")
                        .param("duracionSeg", "7")
                        .with(comoUsuario(marta)).with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String enlace = mapper.readTree(respuesta).path("enlace").asText();
        Long ordenId = Long.valueOf(enlace.substring("/app/modificaciones/".length()));
        assertEquals(marta.getId(), ordenes.findById(ordenId).orElseThrow().getCreadaPor());
        JsonNode detalle = mapper.valueToTree(modificaciones.detalle(ordenId));
        assertTrue(detalle.toString().contains("nota-de-voz.webm") && detalle.toString().contains("FORNITURAS"),
                detalle.toString());
    }

    @Test
    void descartarApuntaQuienYUnDatoQueNoValeEsUn400() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long sinCliente = propuestas.proponer(TipoModeloNuevo.CLAVE, elemento("Cliente que no existe", "PA1-MAL"),
                QuienEs.de(marta), "PA1 mal");

        mvc.perform(multipart("/api/propuestas/" + sinCliente + "/aceptar").with(comoUsuario(marta)).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Elige el cliente."));
        mvc.perform(post("/api/propuestas/" + sinCliente + "/descartar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"no era nuestro\"}").with(comoUsuario(marta)).with(csrf()))
                .andExpect(status().isNoContent());

        PropuestaIa descartada = repositorio.findById(sinCliente).orElseThrow();
        assertEquals(EstadoPropuesta.DESCARTADA, descartada.getEstado());
        assertEquals("no era nuestro", descartada.getMotivoDescarte());
        assertEquals(marta.getId(), descartada.getResueltaPor());
    }

    @Test
    void losTokensDeClaudeSonDelAdminYSuTextoSoloSaleAlCrearlo() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Usuario admin = usuarioDePrueba(usuarios, Rol.ADMIN);
        String cuerpo = "{\"usuarioId\": " + marta.getId() + ", \"nombre\": \"PC de PA1\"}";

        mvc.perform(get("/api/propuestas/tokens").with(comoUsuario(marta))).andExpect(status().isForbidden());
        mvc.perform(post("/api/propuestas/tokens").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                .with(comoUsuario(marta)).with(csrf())).andExpect(status().isForbidden());

        JsonNode creado = mapper.readTree(mvc.perform(post("/api/propuestas/tokens")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(comoUsuario(admin)).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String token = creado.path("token").asText();
        assertTrue(token.startsWith(TokensClaude.PREFIJO) && token.length() > 30, token);
        assertEquals(marta.getId(), tokens.deQuien(token).orElseThrow().usuarioId());

        mvc.perform(get("/api/propuestas/tokens").with(comoUsuario(admin)))
                .andExpect(jsonPath("$[?(@.id==" + creado.path("id").asLong() + ")].nombre").value("PC de PA1"))
                .andExpect(jsonPath("$[?(@.id==" + creado.path("id").asLong() + ")].usuario").value(marta.getNombre()))
                .andExpect(content().string(not(containsString(token))));

        mvc.perform(delete("/api/propuestas/tokens/" + creado.path("id").asLong()).with(comoUsuario(admin))
                .with(csrf())).andExpect(status().isNoContent());
        assertTrue(tokens.deQuien(token).isEmpty(), "revocado, ya no entra");
    }

    // --- Ayudas ---

    /** Un modelo nuevo de AMI propuesto por ese usuario desde una sesión de Claude: pendiente, sin documentos. */
    private Long unModeloPropuesto(String referencia, Usuario quien) {
        return propuestas.proponer(TipoModeloNuevo.CLAVE, elemento("AMI", referencia), QuienEs.de(quien),
                "PA1 " + referencia);
    }

    private ObjectNode elemento(String cliente, String referencia) {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.putArray("documentos");
        elemento.put("cliente", cliente).put("referencia", referencia).put("nombrePrototipo", "").put("nombre", "")
                .put("temporada", "").put("tipoArticulo", "").put("piel", "").put("color", "").put("comentarios", "");
        elemento.putArray("avisos");
        return elemento;
    }
}
