package com.puntotres.packinglist.propuestas.mcp;

import static com.puntotres.packinglist.modelos.ComoUsuario.usuarioDePrueba;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.persistence.TipoArticulo;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.modelos.QuienEs;
import com.puntotres.packinglist.propuestas.modelos.TipoModeloNuevo;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;

/**
 * El MCP, con peticiones JSON-RPC como las que manda un cliente: quién entra,
 * qué herramientas hay y, sobre todo, que proponer no escribe nada y que
 * aceptar solo acepta lo que esa misma conexión ha propuesto. No prueba que un
 * cliente de Claude de verdad lo entienda: eso solo lo dirá conectarlo. Los
 * modelos de este test empiezan por {@code PMC1}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ServidorMcpTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TokensClaude tokens;

    @Autowired
    private com.puntotres.packinglist.propuestas.ProcesadorEntradas procesador;

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private Propuestas propuestas;

    @Autowired
    private PropuestaIaRepository repositorio;

    @Autowired
    private EntradaPropuestaRepository entradas;

    @Autowired
    private ModeloRepository modelos;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void sinUnTokenQueValgaNoSeEntra() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        TokensClaude.Creado revocado = tokens.crear(marta.getId(), "PC que ya no");
        tokens.revocar(revocado.id());
        String cuerpo = "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}";

        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer realm=\"puntotres\""));
        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                .header("Authorization", "Bearer ptc_inventado")).andExpect(status().isUnauthorized());
        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                .header("Authorization", "Bearer " + revocado.token())).andExpect(status().isUnauthorized());
        mvc.perform(get("/mcp")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void unaPaginaDeOtroSitioNoHablaConElMcpDesdeElNavegadorDeAlguien() throws Exception {
        String token = tokenDe(Rol.DESPACHO);

        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"}")
                .header("Origin", "https://otro-sitio.example")).andExpect(status().isForbidden());
        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"}")
                .header("Origin", "http://localhost")).andExpect(status().isOk());
    }

    @Test
    void elSaludoYLasNotificacionesSonLosDelProtocolo() throws Exception {
        String token = tokenDe(Rol.DESPACHO);

        mvc.perform(conToken(token, """
                        {"jsonrpc": "2.0", "id": "a1", "method": "initialize", "params": {"protocolVersion": "2025-03-26",
                         "capabilities": {}, "clientInfo": {"name": "prueba", "version": "0"}}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jsonrpc").value("2.0"))
                .andExpect(jsonPath("$.id").value("a1"))
                .andExpect(jsonPath("$.result.protocolVersion").value("2025-03-26"))
                .andExpect(jsonPath("$.result.capabilities.tools").exists())
                .andExpect(jsonPath("$.result.serverInfo.name").value("puntotres-propuestas"));
        mvc.perform(conToken(token, """
                        {"jsonrpc": "2.0", "id": 2, "method": "initialize", "params": {"protocolVersion": "2099-01-01"}}"""))
                .andExpect(jsonPath("$.result.protocolVersion").value("2025-06-18"));
        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"method\": \"notifications/initialized\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"id\": 3, \"method\": \"resources/list\"}"))
                .andExpect(jsonPath("$.error.code").value(-32601));
        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"id\": 4, \"method\": \"tools/call\", \"params\": {}}"))
                .andExpect(jsonPath("$.error.code").value(-32602));
    }

    @Test
    void hayUnaHerramientaDeProponerPorCadaTipoConSuEsquemaSinDocumentos() throws Exception {
        JsonNode herramientas = llamar(tokenDe(Rol.DESPACHO), "tools/list", null).path("result").path("tools");
        List<String> nombres = new ArrayList<>();
        herramientas.forEach(herramienta -> nombres.add(herramienta.path("name").asText()));

        assertTrue(nombres.containsAll(List.of("buscar_modelos", "buscar_pieles", "proponer_ficha_piel",
                "proponer_prototipo", "proponer_modelo_nuevo", "proponer_orden_taller", "subir_documentos", "ver_propuesta",
                "aceptar_propuesta", "descartar_propuesta")), nombres.toString());
        for (JsonNode herramienta : herramientas) {
            assertEquals("object", herramienta.path("inputSchema").path("type").asText(), herramienta.toString());
            if (herramienta.path("name").asText().startsWith("proponer_")) {
                assertFalse(herramienta.path("inputSchema").path("properties").has("documentos"),
                        "por el MCP no viajan ficheros: " + herramienta.path("name"));
                assertFalse(herramienta.path("inputSchema").path("required").toString().contains("documentos"));
                assertTrue(herramienta.path("description").asText().contains("PENDIENTE"),
                        "la descripción dice que proponer no escribe");
            }
        }
    }

    @Test
    void proponerNoEscribeYAceptarLoHaceANombreDelUsuarioDelToken() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        String token = tokens.crear(marta.getId(), "PC de PMC1").token();

        JsonNode propuesta = herramienta(token, "proponer_modelo_nuevo", elemento("AMI", "PMC1-UNO"));

        Long id = propuesta.path("id").asLong();
        assertEquals("PENDIENTE", propuesta.path("estado").asText());
        assertEquals("PMC1-UNO", propuesta.path("datos").path("referencia").asText());
        assertTrue(propuesta.path("siguiente").asText().contains("aceptar_propuesta"));
        assertTrue(modelos.findByClienteAndCodigo("AMI", "PMC1-UNO").isEmpty(), "proponer no ha escrito nada");
        PropuestaIa pendiente = repositorio.findById(id).orElseThrow();
        assertEquals(CanalEntrada.CLAUDE, entradas.findById(pendiente.getEntradaId()).orElseThrow().getCanal(),
                "queda marcada como venida de Claude");

        JsonNode aceptada = herramienta(token, "aceptar_propuesta", mapper.createObjectNode().put("id", id));

        Modelo creado = modelos.findByClienteAndCodigo("AMI", "PMC1-UNO").orElseThrow();
        assertEquals("/app/modelos/" + creado.getId(), aceptada.path("enlace").asText());
        assertEquals(marta.getNombre(), aceptada.path("aNombreDe").asText());
        PropuestaIa resuelta = repositorio.findById(id).orElseThrow();
        assertEquals(EstadoPropuesta.ACEPTADA, resuelta.getEstado());
        assertEquals(marta.getId(), resuelta.getResueltaPor());

        JsonNode encontrados = herramienta(token, "buscar_modelos", mapper.createObjectNode().put("texto", "pmc1-uno"));
        assertEquals(creado.getId().longValue(), encontrados.path("modelos").get(0).path("id").asLong());
    }

    @Test
    void desdeClaudeSoloSeAceptaLoQueEsaConexionHaPropuesto() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Usuario admin = usuarioDePrueba(usuarios, Rol.ADMIN);
        String token = tokens.crear(marta.getId(), "PC de PMC1").token();
        Long deOtro = propuestas.proponer(TipoModeloNuevo.CLAVE, elemento("AMI", "PMC1-DE-OTRO"), QuienEs.de(admin),
                "PMC1 de otro");

        JsonNode respuesta = llamar(token, "tools/call", mapper.createObjectNode().put("name", "aceptar_propuesta")
                .set("arguments", mapper.createObjectNode().put("id", deOtro)));

        assertTrue(respuesta.path("result").path("isError").asBoolean(), respuesta.toString());
        assertTrue(respuesta.path("result").path("content").get(0).path("text").asText().contains("desde esta conexión"));
        assertEquals(EstadoPropuesta.PENDIENTE, repositorio.findById(deOtro).orElseThrow().getEstado());
        assertTrue(modelos.findByClienteAndCodigo("AMI", "PMC1-DE-OTRO").isEmpty(), "no se ha escrito nada");
    }

    @Test
    void unDatoQueNoValeVuelveComoErrorDeLaHerramientaYNoComoFalloDelProtocolo() throws Exception {
        String token = tokenDe(Rol.DESPACHO);
        modelos.save(new Modelo("AMI", "PMC1-YA", "Ya estaba", TipoArticulo.BOLSO));
        JsonNode propuesta = herramienta(token, "proponer_modelo_nuevo", elemento("Cliente inventado", "PMC1-MAL"));
        assertTrue(propuesta.path("avisos").toString().contains("Cliente inventado"),
                "los avisos del casado le llegan a Claude, para que se los enseñe a la persona");

        JsonNode respuesta = llamar(token, "tools/call", mapper.createObjectNode().put("name", "aceptar_propuesta")
                .set("arguments", mapper.createObjectNode().put("id", propuesta.path("id").asLong())));

        assertTrue(respuesta.path("error").isMissingNode(), "no es un error del protocolo");
        assertTrue(respuesta.path("result").path("isError").asBoolean());
        assertEquals("Elige el cliente.", respuesta.path("result").path("content").get(0).path("text").asText());

        JsonNode descartada = herramienta(token, "descartar_propuesta", mapper.createObjectNode()
                .put("id", propuesta.path("id").asLong()).put("motivo", "cliente mal leído"));
        assertTrue(descartada.path("descartada").asBoolean());
    }

    @Test
    void laFichaYLasFotosSeSubenAparteConLaDireccionQueDaProponer() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        String token = tokens.crear(marta.getId(), "PC de PMC1").token();
        JsonNode propuesta = herramienta(token, "proponer_modelo_nuevo", elemento("AMI", "PMC1-FICHA"));
        Long id = propuesta.path("id").asLong();
        String url = propuesta.path("documentos").path("url").asText();
        assertTrue(url.contains("/mcp/subida/"), propuesta.toString());
        assertTrue(propuesta.path("documentos").path("comando").asText().startsWith("curl "), propuesta.toString());
        String ruta = url.substring(url.indexOf("/mcp/subida/"));

        // curl manda application/octet-stream cuando no reconoce la extensión: el tipo sale entonces del nombre.
        mvc.perform(multipart(ruta)
                        .file(new MockMultipartFile("fichero", "ficha PMC1.pdf", "application/octet-stream",
                                "%PDF-1.4 inventado".getBytes()))
                        .file(new MockMultipartFile("fichero", "foto PMC1.jpg", "application/octet-stream",
                                new byte[] {1, 2, 3})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subidos.length()").value(2));

        List<DocumentoEntrada> suyos = propuestas.documentosDe(id);
        assertEquals(List.of("ficha PMC1.pdf", "foto PMC1.jpg"), suyos.stream().map(DocumentoEntrada::getNombre)
                .toList(), "quedan como documentos de la propuesta: se ven en el detalle y entre las candidatas");
        assertEquals(List.of("application/pdf", "image/jpeg"), suyos.stream().map(DocumentoEntrada::getMime).toList());

        mvc.perform(multipart("/mcp/subida/codigo-inventado")
                        .file(new MockMultipartFile("fichero", "x.pdf", "application/pdf", new byte[] {1})))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("subir_documentos")));

        herramienta(token, "descartar_propuesta", mapper.createObjectNode().put("id", id));
        mvc.perform(multipart(ruta).file(new MockMultipartFile("fichero", "tarde.pdf", "application/pdf",
                        new byte[] {1})))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("resuelta")));
        assertEquals(2, propuestas.documentosDe(id).size(), "a una resuelta ya no se le sube nada");
    }

    @Test
    void subirDocumentosDaOtraDireccionSoloParaLoPropioYPendiente() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        Usuario admin = usuarioDePrueba(usuarios, Rol.ADMIN);
        String token = tokens.crear(marta.getId(), "PC de PMC1").token();
        Long suya = herramienta(token, "proponer_modelo_nuevo", elemento("AMI", "PMC1-OTRA-DIR")).path("id").asLong();
        Long deOtro = propuestas.proponer(TipoModeloNuevo.CLAVE, elemento("AMI", "PMC1-DIR-OTRO"), QuienEs.de(admin),
                "PMC1 de otro");

        JsonNode otra = herramienta(token, "subir_documentos", mapper.createObjectNode().put("id", suya));
        JsonNode ajena = llamar(token, "tools/call", mapper.createObjectNode().put("name", "subir_documentos")
                .set("arguments", mapper.createObjectNode().put("id", deOtro)));

        assertTrue(otra.path("url").asText().contains("/mcp/subida/"), otra.toString());
        assertTrue(ajena.path("result").path("isError").asBoolean(), ajena.toString());
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void unUsuarioDesactivadoSeQuedaFueraAunqueSuTokenNoSeHayaRevocado() throws Exception {
        Usuario temporal = usuarios.crear(new Usuarios.Alta("PMC1 Temporal", "pmc1-temporal-" + System.nanoTime(),
                "prueba", Rol.DESPACHO));
        String token = tokens.crear(temporal.getId(), "PC de PMC1").token();
        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"}"))
                .andExpect(status().isOk());

        usuarios.cambiar(temporal.getId(), null, null, false, null);

        mvc.perform(conToken(token, "{\"jsonrpc\": \"2.0\", \"id\": 2, \"method\": \"ping\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loQueNoVinoDeClaudeNoSeTocaAunqueSeaDelMismoUsuario() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        String token = tokens.crear(marta.getId(), "PC de PMC1").token();
        // Una entrada que llegó por otro canal (un fichero soltado, un correo), aunque fuera a su nombre.
        Long entrada = propuestas.recibir(new Propuestas.NuevaEntrada(CanalEntrada.FICHERO, null, marta.getNombre(),
                null, "PMC1 por otro canal", "texto que alguien mandó", null, null, List.of(), marta.getId(), false));
        com.puntotres.packinglist.propuestas.DoblesPropuestas.esperar(procesador);
        Long deOtroCanal = repositorio.findByEntradaIdOrderById(entrada).get(0).getId();

        for (String herramienta : List.of("aceptar_propuesta", "descartar_propuesta")) {
            JsonNode respuesta = llamar(token, "tools/call", mapper.createObjectNode().put("name", herramienta)
                    .set("arguments", mapper.createObjectNode().put("id", deOtroCanal)));
            assertTrue(respuesta.path("result").path("isError").asBoolean(), herramienta + ": " + respuesta);
        }
        assertEquals(EstadoPropuesta.PENDIENTE, repositorio.findById(deOtroCanal).orElseThrow().getEstado());
    }

    @Test
    void unaOrdenCuyoModeloSeHaBorradoEsUnErrorDeLaHerramientaNoUnFalloDelServidor() throws Exception {
        Usuario marta = usuarioDePrueba(usuarios, Rol.DESPACHO);
        String token = tokens.crear(marta.getId(), "PC de PMC1").token();
        Modelo efimero = modelos.save(new Modelo("AMI", "PMC1EFIMERO", "Se va a borrar", TipoArticulo.BOLSO));
        ObjectNode orden = mapper.createObjectNode().put("cliente", "").put("modelo", "PMC1EFIMERO")
                .put("titulo", "Asa más larga").put("texto", "Dos centímetros más.");
        orden.putArray("razones");
        orden.putArray("avisos");
        Long id = herramienta(token, "proponer_orden_taller", orden).path("id").asLong();
        modelos.delete(efimero);

        JsonNode respuesta = mapper.readTree(mvc.perform(conToken(token, mapper.createObjectNode()
                        .put("jsonrpc", "2.0").put("id", 9).put("method", "tools/call")
                        .set("params", mapper.createObjectNode().put("name", "aceptar_propuesta")
                                .set("arguments", mapper.createObjectNode().put("id", id))).toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));

        assertTrue(respuesta.path("result").path("isError").asBoolean(), respuesta.toString());
        assertEquals(EstadoPropuesta.PENDIENTE, repositorio.findById(id).orElseThrow().getEstado());
    }

    // --- Ayudas ---

    private String tokenDe(Rol rol) {
        return tokens.crear(usuarioDePrueba(usuarios, rol).getId(), "PC de PMC1").token();
    }

    private MockHttpServletRequestBuilder conToken(String token, String cuerpo) {
        return post("/mcp").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                .header("Authorization", "Bearer " + token);
    }

    private JsonNode llamar(String token, String metodo, JsonNode parametros) throws Exception {
        ObjectNode mensaje = mapper.createObjectNode().put("jsonrpc", "2.0").put("id", 7).put("method", metodo);
        if (parametros != null) {
            mensaje.set("params", parametros);
        }
        return mapper.readTree(mvc.perform(conToken(token, mensaje.toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Llama a una herramienta y devuelve el JSON que trae su texto; falla si la herramienta dio error. */
    private JsonNode herramienta(String token, String nombre, JsonNode argumentos) throws Exception {
        JsonNode respuesta = llamar(token, "tools/call", mapper.createObjectNode().put("name", nombre)
                .set("arguments", argumentos));
        assertFalse(respuesta.path("result").path("isError").asBoolean(true), respuesta.toString());
        return mapper.readTree(respuesta.path("result").path("content").get(0).path("text").asText());
    }

    private ObjectNode elemento(String cliente, String referencia) {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.put("cliente", cliente).put("referencia", referencia).put("nombrePrototipo", "").put("nombre", "")
                .put("temporada", "").put("tipoArticulo", "").put("piel", "").put("color", "").put("comentarios", "");
        elemento.putArray("avisos");
        return elemento;
    }
}
