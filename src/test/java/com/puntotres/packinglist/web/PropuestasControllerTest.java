package com.puntotres.packinglist.web;

import static com.puntotres.packinglist.propuestas.DoblesPropuestas.pdf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.persistence.FichaPiel;
import com.puntotres.packinglist.propuestas.DoblesPropuestas;
import com.puntotres.packinglist.propuestas.LectorIaFalso;
import com.puntotres.packinglist.propuestas.ProcesadorEntradas;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.Propuestas.NuevaEntrada;
import com.puntotres.packinglist.propuestas.ia.LecturaFallida;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntradaRepository;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;
import com.puntotres.packinglist.propuestas.pieles.TipoFichaPiel;
import com.puntotres.packinglist.service.pieles.BibliotecaPieles;
import com.puntotres.packinglist.testutil.FotosDePrueba;

/**
 * La bandeja de propuestas y el detalle de una, con la IA de mentira de
 * {@link DoblesPropuestas} y el tipo «ficha de piel» de verdad, que es el que
 * pinta el formulario. Cada test usa su proveedor {@code PROPWEB …}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(DoblesPropuestas.class)
class PropuestasControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Propuestas servicio;

    @Autowired
    private ProcesadorEntradas procesador;

    @Autowired
    private LectorIaFalso ia;

    @Autowired
    private TipoFichaPiel tipoPiel;

    @Autowired
    private BibliotecaPieles biblioteca;

    @Autowired
    private PropuestaIaRepository propuestas;

    @Autowired
    private EntradaPropuestaRepository entradas;

    @Autowired
    private DocumentoEntradaRepository documentos;

    @Autowired
    private ObjectMapper mapper;

    @BeforeEach
    void iaDePartida() {
        DoblesPropuestas.esperar(procesador);
        ia.reiniciar();
    }

    // --- La bandeja ---

    @Test
    void elMenuLlevaLaEstrellaArribaALaDerechaConLoQueHayPendiente() throws Exception {
        unaPropuestaDePiel("Propweb Menu", "Napa Menu", "");

        String menu = mvc.perform(get("/menu")).andReturn().getResponse().getContentAsString();

        assertTrue(menu.contains("<a class=\"estrella-propuestas\" href=\"/propuestas\""), "la estrella lleva a la bandeja");
        assertTrue(menu.contains("class=\"estrella-contador\""), "con el número de lo pendiente encima");
        assertTrue(menu.contains("pendientes de revisar"));
        assertTrue(menu.indexOf("estrella-propuestas") < menu.indexOf("</header>"), "va en la cabecera, no entre las tarjetas");
        assertFalse(menu.contains("menu-tarjeta\" href=\"/propuestas\""), "ya no es una casilla del menú");
    }

    @Test
    void losAjustesDeLaIaSonUnEnlaceConSuIconoYNoUnBoton() throws Exception {
        String bandeja = mvc.perform(get("/propuestas")).andReturn().getResponse().getContentAsString();

        assertTrue(bandeja.contains("<a class=\"enlace-ajustes\" href=\"/propuestas/ajustes\">"), bandeja);
        assertFalse(bandeja.contains("class=\"boton secundario\" href=\"/propuestas/ajustes\""));
    }

    @Test
    void laBandejaEnsenaLoPendienteLoSinClasificarYLosErroresConSuReintentar() throws Exception {
        PropuestaIa piel = unaPropuestaDePiel("Propweb Bandeja", "Napa Bandeja",
                "\"gruesoMinimo\": 0.12, \"gruesoMaximo\": 0.14, \"gruesoUnidad\": \"cm\"");
        ia.reiniciar();
        Long sinClasificar = recibir("Fwd: listino bandeja", null);
        ia.fallo = new LecturaFallida("El modelo m-viejo ya no está disponible: elige otro en Ajustes de la IA.",
                null, true);
        Long fallida = recibir("Fwd: fallida bandeja", TipoFichaPiel.CLAVE);

        mvc.perform(get("/propuestas"))
                .andExpect(status().isOk())
                .andExpect(view().name("propuestas"))
                .andExpect(content().string(containsString(">Ficha de piel</span>")))
                .andExpect(content().string(containsString("href=\"/propuestas/" + piel.getId() + "\"")))
                .andExpect(content().string(containsString("NAPA BANDEJA")))
                .andExpect(content().string(containsString("1 aviso<")))
                .andExpect(content().string(containsString(">Sin clasificar</span>")))
                .andExpect(content().string(containsString("«Fwd: listino bandeja»")))
                .andExpect(content().string(containsString("No se ha podido leer.")))
                .andExpect(content().string(containsString("Ajustes de la IA.")))
                .andExpect(content().string(containsString("/propuestas/entrada/" + fallida + "/reintentar")))
                .andExpect(content().string(containsString("href=\"/propuestas/ajustes\"")))
                .andExpect(content().string(containsString("Que lo decida la IA")))
                .andExpect(content().string(containsString("<option value=\"FICHA_PIEL\">Ficha de piel</option>")));
        assertTrue(propuestas.findByEntradaIdOrderById(sinClasificar).get(0).getTipo() == null);

        mvc.perform(get("/propuestas").param("ver", "aceptadas"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("NAPA BANDEJA"))));
        mvc.perform(get("/propuestas").param("ver", "no-existe")).andExpect(status().isOk());
    }

    @Test
    void soltarUnFicheroCreaLaEntradaYLaBandejaPreguntaComoVa() throws Exception {
        ia.extractor = (material, tipo) -> elementos("\"proveedor\": \"Propweb Soltar\", \"nombre\": \"Napa Soltada\"");
        long antes = entradas.count();

        mvc.perform(multipart("/propuestas/entrada")
                        .file(new MockMultipartFile("ficheros", "C:\\fichas\\soltada.pdf", "application/pdf", pdf(1)))
                        .param("tipo", TipoFichaPiel.CLAVE).param("instruccion", "para AMI"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/propuestas"))
                .andExpect(flash().attribute("mensaje", containsString("Recibido")));
        DoblesPropuestas.esperar(procesador);

        assertEquals(antes + 1, entradas.count());
        Long entrada = entradas.findAll().stream().mapToLong(e -> e.getId()).max().orElseThrow();
        assertEquals("para AMI", entradas.findById(entrada).orElseThrow().getInstruccion());
        assertEquals("soltada.pdf", documentos.findByEntradaIdOrderById(entrada).get(0).getNombre(),
                "sin la ruta que le pone el navegador");
        assertEquals("Piel NAPA SOLTADA · proveedor nuevo: PROPWEB SOLTAR",
                propuestas.findByEntradaIdOrderById(entrada).get(0).getTitulo());
        mvc.perform(get("/propuestas/estado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leyendo").isArray())
                .andExpect(jsonPath("$.pendientes").isNumber());
    }

    @Test
    void loQueNoSePuedeSubirVuelveConSuMotivo() throws Exception {
        long antes = entradas.count();

        mvc.perform(multipart("/propuestas/entrada")
                        .file(new MockMultipartFile("ficheros", "gordo.pdf", "application/pdf",
                                new byte[Propuestas.MAX_BYTES_ADJUNTO + 1])))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("mensajeError", containsString("«gordo.pdf» pesa más de 25 MB")));
        mvc.perform(multipart("/propuestas/entrada"))
                .andExpect(flash().attribute("mensajeError", containsString("al menos un fichero")));

        assertEquals(antes, entradas.count());
    }

    // --- El detalle ---

    @Test
    void elDetalleEnsenaElFormularioConCadaAvisoJuntoASuCampo() throws Exception {
        PropuestaIa propuesta = unaPropuestaDePiel("Propweb Detalle", "Napa Detalle", """
                "superficieMinima": 18, "superficieMaxima": 22, "superficieUnidad": "sq.ft",
                "tramos": [{"precio": 5.2, "precioUnidad": "sq.ft", "moneda": "USD", "minimo": null,
                            "minimoUnidad": "", "textoOriginal": "USD 5.20 / sq.ft"}]""");
        Long documento = documentos.findByEntradaIdOrderById(propuesta.getEntradaId()).get(0).getId();

        String html = mvc.perform(get("/propuestas/" + propuesta.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("propuestas-detalle"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(html.contains("data-campo=\"nombre\" value=\"NAPA DETALLE\""), "el formulario llega ya relleno");
        assertTrue(html.contains("data-campo=\"superficie\" value=\"1,67-2,04\""), "con la superficie ya en m²");
        assertTrue(html.matches("(?s).*data-campo=\"superficie\".{0,400}<span class=\"aviso-campo\">Convertido: "
                + "el documento dice 18-22 sq.ft.*"), "la cuenta va junto a su campo, sin destacar");
        assertTrue(html.contains("<span class=\"aviso-campo revisar\">«USD 5.20 / sq.ft»"),
                "y lo que pide revisar, destacado");
        assertTrue(html.contains("Proveedor nuevo"));
        assertTrue(html.contains("href=\"/propuestas/documento/" + documento + "\""), "el PDF, con su enlace");
        assertFalse(html.contains("<iframe"), "y sin enseñarlo dentro: solo el enlace, como en la carga en batería");
        assertTrue(html.contains("data-documento=\"" + documento + "\"") && html.contains("Elegir sus fotos"),
                "al lado, el botón que abre sus imágenes");
        assertTrue(html.contains("data-url=\"/propuestas/" + propuesta.getId() + "/aceptar\""));
        assertTrue(html.contains("Leída con "), "dice con qué modelo se leyó");
        assertTrue(html.contains("id=\"fotosCandidatas\""));

        mvc.perform(get("/propuestas/999999")).andExpect(status().isNotFound());
    }

    @Test
    void aceptarEscribeLaFichaConLoCorregidoYDejaElEnlace() throws Exception {
        PropuestaIa propuesta = unaPropuestaDePiel("Propweb Aceptar", "Napa Leida",
                "\"gruesoMinimo\": 1.2, \"gruesoMaximo\": 1.4, \"gruesoUnidad\": \"mm\"");

        String respuesta = mvc.perform(post("/propuestas/" + propuesta.getId() + "/aceptar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"datos": {"nombre": "Napa Corregida", "grueso": "1,5",
                                           "tramos": [{"moq": "50", "precio": "45"}]}, "fotos": []}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andReturn().getResponse().getContentAsString();

        String enlace = mapper.readTree(respuesta).path("enlace").asText();
        Long fichaId = Long.valueOf(enlace.substring("/biblioteca-pieles/".length()));
        FichaPiel ficha = biblioteca.ficha(fichaId).orElseThrow();
        assertEquals("NAPA CORREGIDA", ficha.getNombre(), "se guarda lo corregido en el formulario");
        assertEquals(1.5, ficha.getGruesoMinMm(), 1e-9);
        assertEquals("PROPWEB ACEPTAR", biblioteca.proveedor(ficha.getProveedorId()).orElseThrow().getNombre(),
                "lo que el formulario no manda sigue siendo lo leído");
        assertEquals(45.0, biblioteca.preciosDe(fichaId).get(0).getPrecioEurM2(), 1e-9);
        assertEquals(1, biblioteca.documentosDe(fichaId).size(), "con el PDF original como documento de la piel");
        assertEquals(EstadoPropuesta.ACEPTADA, propuestas.findById(propuesta.getId()).orElseThrow().getEstado());

        mvc.perform(get("/propuestas/" + propuesta.getId()))
                .andExpect(content().string(containsString("Aceptada el")))
                .andExpect(content().string(containsString("href=\"" + enlace + "\"")))
                .andExpect(content().string(not(containsString("id=\"aceptarPropuesta\""))));
        mvc.perform(post("/propuestas/" + propuesta.getId() + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {}, \"fotos\": []}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("ya está aceptada")));
    }

    @Test
    void aceptarConUnDatoQueNoValeEsUn400YLaPropuestaSiguePendiente() throws Exception {
        PropuestaIa propuesta = unaPropuestaDePiel("Propweb Invalida", "Napa Invalida", "");

        mvc.perform(post("/propuestas/" + propuesta.getId() + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {\"grueso\": \"gordito\"}, \"fotos\": []}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.mensaje").value(containsString("gordito")));

        assertEquals(EstadoPropuesta.PENDIENTE, propuestas.findById(propuesta.getId()).orElseThrow().getEstado());
        assertTrue(biblioteca.proveedorLlamado("Propweb Invalida").isEmpty(),
                "todo o nada: ni el proveedor se ha dado de alta");
    }

    @Test
    void descartarCambiarTipoYBorrar() throws Exception {
        PropuestaIa propuesta = unaPropuestaDePiel("Propweb Descartar", "Napa Descartar", "");

        mvc.perform(post("/propuestas/" + propuesta.getId() + "/descartar").param("motivo", "Ya la teníamos"))
                .andExpect(redirectedUrl("/propuestas"))
                .andExpect(flash().attribute("mensaje", containsString("descartada")));
        mvc.perform(get("/propuestas").param("ver", "descartadas"))
                .andExpect(content().string(containsString("Descartada: Ya la teníamos")))
                .andExpect(content().string(containsString("/propuestas/" + propuesta.getId() + "/borrar")));
        mvc.perform(post("/propuestas/" + propuesta.getId() + "/borrar"))
                .andExpect(redirectedUrl("/propuestas?ver=descartadas"));
        assertTrue(propuestas.findById(propuesta.getId()).isEmpty());

        ia.reiniciar();
        ia.disponible = false;
        Long entrada = recibir("Fwd: elegir tipo a mano", null);
        Long sinTipo = propuestas.findByEntradaIdOrderById(entrada).get(0).getId();
        mvc.perform(get("/propuestas/" + sinTipo))
                .andExpect(content().string(containsString("No se sabe de qué tipo es")))
                .andExpect(content().string(not(containsString("id=\"aceptarPropuesta\""))));
        mvc.perform(post("/propuestas/" + sinTipo + "/tipo").param("tipo", TipoFichaPiel.CLAVE))
                .andExpect(redirectedUrl("/propuestas/" + sinTipo));
        mvc.perform(get("/propuestas/" + sinTipo))
                .andExpect(content().string(containsString("data-campo=\"nombre\" value=\"\"")))
                .andExpect(content().string(containsString("id=\"aceptarPropuesta\"")));
    }

    @Test
    void reintentarUnaEntradaFallida() throws Exception {
        ia.fallo = new LecturaFallida("No hay manera", null, true);
        Long fallida = recibir("Fwd: reintentar web", TipoFichaPiel.CLAVE);
        ia.reiniciar();
        ia.extractor = (material, tipo) -> elementos("\"proveedor\": \"Propweb Reintento\", \"nombre\": \"Napa Reintento\"");

        mvc.perform(post("/propuestas/entrada/" + fallida + "/reintentar"))
                .andExpect(redirectedUrl("/propuestas"))
                .andExpect(flash().attribute("mensaje", containsString("volviendo a leer")));
        DoblesPropuestas.esperar(procesador);

        assertEquals(1, propuestas.findByEntradaIdOrderById(fallida).size());
    }

    // --- Documentos e imágenes ---

    @Test
    void soloElPdfYLasImagenesSeAbrenEnLineaLoDemasSeDescarga() throws Exception {
        ia.disponible = false;
        Long entrada = servicio.recibir(new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, "tipos de fichero",
                null, null, null, List.of(new Adjunto("ficha.pdf", "application/pdf", pdf(1)),
                        new Adjunto("pagina.html", "text/html", "<script>alert(1)</script>"
                                .getBytes(StandardCharsets.UTF_8)),
                        new Adjunto("foto.jpg", "image/jpeg", FotosDePrueba.jpeg(400, 300, Color.GRAY)),
                        new Adjunto("dibujo.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8)))));
        DoblesPropuestas.esperar(procesador);
        List<DocumentoEntrada> suyos = documentos.findByEntradaIdOrderById(entrada);

        mvc.perform(get("/propuestas/documento/" + suyos.get(0).getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("inline")));
        mvc.perform(get("/propuestas/documento/" + suyos.get(1).getId()))
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get("/propuestas/documento/" + suyos.get(2).getId()))
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("Content-Disposition", containsString("inline")));
        mvc.perform(get("/propuestas/documento/" + suyos.get(3).getId()))
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string("Content-Disposition", containsString("attachment")));
        mvc.perform(get("/propuestas/documento/999999")).andExpect(status().isNotFound());
    }

    @Test
    void lasCandidatasSonLasAdjuntasYLasIncrustadasYNoLasPaginasYSoloSeGuardanLasMarcadas() throws Exception {
        ia.extractor = (material, tipo) -> elementos("\"proveedor\": \"Propweb Fotos\", \"nombre\": \"Napa Fotos\"");
        Long entrada = servicio.recibir(new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, "con fotos", null,
                null, TipoFichaPiel.CLAVE, List.of(
                        new Adjunto("ficha-con-foto.pdf", "application/pdf", pdfConImagen(500, 400)),
                        new Adjunto("piel.jpg", "image/jpeg", FotosDePrueba.jpeg(800, 600, Color.ORANGE)),
                        new Adjunto("logo.png", "image/png", FotosDePrueba.jpeg(120, 60, Color.RED)))));
        DoblesPropuestas.esperar(procesador);
        Long id = propuestas.findByEntradaIdOrderById(entrada).get(0).getId();
        Long foto = documentos.findByEntradaIdOrderById(entrada).get(1).getId();

        JsonNode candidatas = mapper.readTree(mvc.perform(get("/propuestas/" + id + "/candidatas"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        assertEquals(2, candidatas.size(), "la imagen incrustada del PDF y la foto adjunta; ni la página pintada ni el "
                + "logo: " + candidatas);
        JsonNode incrustada = candidatas.get(0);
        assertTrue(incrustada.path("clave").asText().startsWith("pdf:"), incrustada.toString());
        assertEquals(500, incrustada.path("ancho").asInt());
        assertEquals("doc:" + foto, candidatas.get(1).path("clave").asText());
        mvc.perform(get(incrustada.path("url").asText()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        Long pdf = documentos.findByEntradaIdOrderById(entrada).get(0).getId();
        JsonNode delPdf = mapper.readTree(mvc.perform(get("/propuestas/" + id + "/candidatas?documento=" + pdf))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, delPdf.size(), "las de «Elegir sus fotos»: solo las de ese PDF: " + delPdf);
        assertTrue(delPdf.get(0).path("clave").asText().startsWith("pdf:"));
        JsonNode adjuntas = mapper.readTree(mvc.perform(get("/propuestas/" + id + "/candidatas?adjuntas=true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, adjuntas.size(), "solo la foto adjunta, sin abrir el PDF: " + adjuntas);
        assertEquals("doc:" + foto, adjuntas.get(0).path("clave").asText());
        assertEquals(0, mapper.readTree(mvc.perform(get("/propuestas/" + id + "/candidatas?documento=999999"))
                .andReturn().getResponse().getContentAsString()).size(), "un documento de otra entrada no da ninguna");

        String respuesta = mvc.perform(post("/propuestas/" + id + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {}, \"fotos\": [\"" + incrustada.path("clave").asText() + "\"]}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Long fichaId = Long.valueOf(mapper.readTree(respuesta).path("enlace").asText()
                .substring("/biblioteca-pieles/".length()));
        assertEquals(1, biblioteca.fotosDe(fichaId).size(), "solo la marcada: la otra no entra sin elegirla");
    }

    @Test
    void unaCandidataCaducadaNoAcepta() throws Exception {
        PropuestaIa propuesta = unaPropuestaDePiel("Propweb Caducada", "Napa Caducada", "");

        mvc.perform(post("/propuestas/" + propuesta.getId() + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {}, \"fotos\": [\"pdf:00000000-0000-0000-0000-000000000000:imagen-1\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(containsString("han caducado")));

        assertEquals(EstadoPropuesta.PENDIENTE, propuestas.findById(propuesta.getId()).orElseThrow().getEstado());
        assertTrue(biblioteca.proveedorLlamado("Propweb Caducada").isEmpty());
        mvc.perform(get("/propuestas/candidata/00000000-0000-0000-0000-000000000000/imagen-1"))
                .andExpect(status().isNotFound());
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void elegirElProveedorParecidoDeUnaPielQueYaExisteSeVeComoActualizacionAlReabrir() throws Exception {
        Long ficha = biblioteca.crear("Propweb Toscana", "Napa Toscana", null, null).ficha().getId();
        PropuestaIa propuesta = unaPropuestaDePiel("Propweb Toscana SRL", "Napa Toscana",
                "\"gruesoMinimo\": 1.2, \"gruesoMaximo\": 1.4, \"gruesoUnidad\": \"mm\"");
        mvc.perform(get("/propuestas/" + propuesta.getId()))
                .andExpect(content().string(containsString("Es PROPWEB TOSCANA")))
                .andExpect(content().string(not(containsString("Esta piel ya está en la biblioteca"))));

        // La persona pulsa «Es PROPWEB TOSCANA» y Aceptar: con ese proveedor, la piel ya existe.
        mvc.perform(post("/propuestas/" + propuesta.getId() + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {\"proveedor\": \"PROPWEB TOSCANA\"}, \"fotos\": []}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.recargar").value(true))
                .andExpect(jsonPath("$.mensaje").value(containsString("ya está en la biblioteca")));

        // Lo elegido no se pierde: al reabrir ya es una actualización, y se puede aceptar.
        mvc.perform(get("/propuestas/" + propuesta.getId()))
                .andExpect(content().string(containsString("Esta piel ya está en la biblioteca")))
                .andExpect(content().string(containsString("data-campo=\"proveedor\" value=\"PROPWEB TOSCANA\"")));
        mvc.perform(post("/propuestas/" + propuesta.getId() + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {}, \"fotos\": []}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enlace").value("/biblioteca-pieles/" + ficha));
        assertEquals(1.2, biblioteca.ficha(ficha).orElseThrow().getGruesoMinMm(), 1e-9, "el hueco se ha rellenado");
        assertTrue(biblioteca.proveedorLlamado("Propweb Toscana SRL").isEmpty(), "y no se ha creado el duplicado");
    }

    // --- Los tipos de la app de modelos, vistos desde el menú ---

    @Test
    void unModeloNuevoSeRevisaYSeAceptaEnElMenuSinUsuario() throws Exception {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.putArray("documentos");
        elemento.put("cliente", "AMI").put("referencia", "PROPWEB-APP-1").put("nombrePrototipo", "")
                .put("nombre", "Bolso del menú").put("temporada", "PROPWEB SS99").put("tipoArticulo", "")
                .put("piel", "Napa").put("color", "").put("comentarios", "Modifs 02/12/26. Corps +30% plus grand.");
        elemento.putArray("avisos");
        Long id = servicio.proponer("MODELO_NUEVO", elemento,
                new com.puntotres.packinglist.propuestas.tipo.QuienAcepta(null, "Marta"), "Propweb app");

        String detalle = mvc.perform(get("/propuestas/" + id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(detalle.contains("class=\"origen-propuesta\"") && detalle.contains("class=\"tarjeta propuesto\""),
                "de dónde llegó, al lado del título, y lo que se propone debajo");
        assertTrue(detalle.contains("data-campo=\"referencia\"") && detalle.contains("value=\"PROPWEB-APP-1\"")
                && detalle.contains("data-campo=\"nombre\"") && detalle.contains("data-campo=\"tipoArticulo\"")
                && detalle.contains("data-campo=\"cliente\"") && detalle.contains("data-campo=\"temporadaId\""),
                "todos los campos del modelo se editan");
        assertEquals(3, detalle.split("data-etapa", -1).length - 1, "la etapa son tres botones");
        assertTrue(detalle.contains("data-leida=\"PROPWEB SS99\"") && detalle.contains("href=\"/temporadas\""),
                "la temporada leída, para crearla si el cliente no la tiene, y el lápiz a las temporadas");
        assertFalse(detalle.contains("Por qué llega") || detalle.contains("Corps +30% plus grand."),
                "el porqué ya no se enseña (petición del usuario, diciembre de 2026)");
        assertTrue(detalle.contains("Desde Claude (Marta)") && !detalle.contains("Fichero subido"),
                "dice de dónde vino: no es un fichero que alguien haya soltado");
        assertTrue(detalle.contains("Claude no ha subido la ficha técnica ni fotos")
                && detalle.contains("id=\"subirDocumentos\""), "y que se pueden añadir aquí");
        assertTrue(detalle.contains("id=\"aceptarPropuesta\"") && detalle.contains("Aceptar y crear el modelo"),
                "se acepta aquí, sin usuario (decisión del usuario, hasta el login de Microsoft)");
        assertFalse(detalle.contains("href=\"/app/propuestas/" + id + "\""), "ya no manda a la app");

        mvc.perform(post("/propuestas/" + id + "/aceptar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"datos\": {\"etapa\": \"PRODUCCION\", \"nombre\": \"Bolso corregido\"}, \"fotos\": []}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enlace", containsString("/app/modelos/")));
        PropuestaIa aceptada = propuestas.findById(id).orElseThrow();
        assertEquals(EstadoPropuesta.ACEPTADA, aceptada.getEstado());
        assertEquals(null, aceptada.getResueltaPor(), "sin usuario: el menú no tiene login");
        assertTrue(aceptada.getDatos().contains("Bolso corregido") && aceptada.getDatos().contains("PRODUCCION"));
    }

    @Test
    void aUnaPropuestaPendienteSeLeAnadenLaFichaYFotosSinPerderLoTecleado() throws Exception {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.putArray("documentos");
        elemento.put("cliente", "AMI").put("referencia", "PROPWEB-SUBIR-1").put("nombrePrototipo", "")
                .put("nombre", "Bolso leído").put("temporada", "").put("tipoArticulo", "")
                .put("piel", "").put("color", "").put("comentarios", "");
        elemento.putArray("avisos");
        Long id = servicio.proponer("MODELO_NUEVO", elemento,
                new com.puntotres.packinglist.propuestas.tipo.QuienAcepta(null, "Marta"), "Propweb subir");

        mvc.perform(multipart("/propuestas/" + id + "/documentos")
                        .file(new MockMultipartFile("ficheros", "ficha subida.pdf", "application/octet-stream", pdf(1)))
                        .param("datos", "{\"nombre\": \"Bolso tecleado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guardados[0]").value("ficha subida.pdf"));

        String detalle = mvc.perform(get("/propuestas/" + id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(detalle.contains("ficha subida.pdf") && detalle.contains("data-nombre=\"ficha subida.pdf\""),
                "el PDF sale en los documentos, con «Elegir sus fotos» aunque curl no dijera que es un PDF");
        assertTrue(propuestas.findById(id).orElseThrow().getDatos().contains("Bolso tecleado"),
                "lo tecleado antes de subir se ha guardado: la página se recarga");

        mvc.perform(multipart("/propuestas/" + id + "/documentos"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Elige o suelta al menos un fichero."));

        servicio.descartar(id, null);
        mvc.perform(multipart("/propuestas/" + id + "/documentos")
                        .file(new MockMultipartFile("ficheros", "tarde.pdf", "application/pdf", pdf(1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(containsString("ya está resuelta")));
    }

    @Test
    void unaOrdenABachirSeVeEnElMenuPeroSeAceptaEnLaApp() throws Exception {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.putArray("documentos");
        elemento.put("modelo", "PROPWEB-NO-EXISTE").put("cliente", "").put("titulo", "Bajar el asa")
                .put("texto", "Bajar el asa un centímetro");
        elemento.putArray("razones");
        elemento.putArray("avisos");
        Long id = servicio.proponer("ORDEN_TALLER", elemento,
                new com.puntotres.packinglist.propuestas.tipo.QuienAcepta(null, "Marta"), "Propweb orden");

        String detalle = mvc.perform(get("/propuestas/" + id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(detalle.contains("href=\"/app/propuestas/" + id + "\""), "con el enlace a donde se acepta");
        assertFalse(detalle.contains("id=\"aceptarPropuesta\""), "la orden va con usuario y su nota de voz");
        mvc.perform(post("/propuestas/" + id + "/aceptar").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje", containsString("app de modelos")));
        assertEquals(EstadoPropuesta.PENDIENTE, propuestas.findById(id).orElseThrow().getEstado(),
                "y saltándose la pantalla tampoco se acepta");
    }

    @Test
    void laTemporadaQueNombraLaFichaSeCreaVaciaDesdeLaPropuesta() throws Exception {
        mvc.perform(post("/propuestas/temporadas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\": \"AMI\", \"temporada\": \" PROPWEB T1 \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.temporada").value("PROPWEB T1"))
                .andExpect(jsonPath("$.cliente").value("AMI"));
        mvc.perform(get("/propuestas/temporadas").param("cliente", "AMI"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"temporada\":\"PROPWEB T1\"")));

        mvc.perform(post("/propuestas/temporadas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\": \"AMI\", \"temporada\": \"PROPWEB T1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Ya existe")));
        mvc.perform(post("/propuestas/temporadas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\": \"NADIE\", \"temporada\": \"PROPWEB T2\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/propuestas/temporadas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cliente\": \"AMI\", \"temporada\": \"  \"}"))
                .andExpect(status().isBadRequest());
    }

    // --- Ayudas ---

    /** Una propuesta pendiente de ficha de piel, «leída» de un PDF por la IA de mentira. */
    private PropuestaIa unaPropuestaDePiel(String proveedor, String nombre, String masCampos) {
        ia.reiniciar();
        ia.extractor = (material, tipo) -> elementos("\"proveedor\": \"" + proveedor + "\", \"nombre\": \"" + nombre
                + "\"" + (masCampos.isBlank() ? "" : ", " + masCampos));
        Long entrada = recibir("Fwd: " + nombre, TipoFichaPiel.CLAVE);
        return propuestas.findByEntradaIdOrderById(entrada).get(0);
    }

    private Long recibir(String asunto, String tipo) {
        Long id = servicio.recibir(new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, asunto, null, null, tipo,
                List.of(new Adjunto("ficha.pdf", "application/pdf", pdf(1)))));
        DoblesPropuestas.esperar(procesador);
        return id;
    }

    /** Lo que devolvería el modelo: un elemento con todas las claves del esquema, vacías salvo las dadas. */
    private String elementos(String campos) {
        try {
            ObjectNode elemento = mapper.createObjectNode();
            JsonNode propiedades = mapper.readTree(tipoPiel.esquema()).at("/properties/elementos/items/properties");
            for (Iterator<Map.Entry<String, JsonNode>> todas = propiedades.properties().iterator(); todas.hasNext(); ) {
                Map.Entry<String, JsonNode> campo = todas.next();
                JsonNode suTipo = campo.getValue().path("type");
                if (suTipo.isArray()) {
                    elemento.putNull(campo.getKey());
                } else if ("array".equals(suTipo.asText())) {
                    elemento.putArray(campo.getKey());
                } else {
                    elemento.put(campo.getKey(), "");
                }
            }
            elemento.putArray("documentos").add(1);
            elemento.setAll((ObjectNode) mapper.readTree("{" + campos + "}"));
            return mapper.createObjectNode().set("elementos", mapper.createArrayNode().add(elemento)).toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Un PDF de una página con una imagen incrustada de ese tamaño. */
    private static byte[] pdfConImagen(int ancho, int alto) throws Exception {
        try (PDDocument documento = new PDDocument(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            PDPage pagina = new PDPage();
            documento.addPage(pagina);
            BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D lienzo = imagen.createGraphics();
            lienzo.setColor(Color.ORANGE);
            lienzo.fillRect(0, 0, ancho, alto);
            lienzo.dispose();
            PDImageXObject incrustada = LosslessFactory.createFromImage(documento, imagen);
            try (PDPageContentStream contenido = new PDPageContentStream(documento, pagina)) {
                contenido.drawImage(incrustada, 50, 400, 250, 200);
            }
            documento.save(salida);
            return salida.toByteArray();
        }
    }
}
