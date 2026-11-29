package com.puntotres.packinglist.propuestas;

import static com.puntotres.packinglist.propuestas.DoblesPropuestas.TIPO;
import static com.puntotres.packinglist.propuestas.DoblesPropuestas.pdf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.puntotres.packinglist.modelos.ComoUsuario;
import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.Propuestas.NuevaEntrada;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.LecturaFallida;
import com.puntotres.packinglist.propuestas.ia.Reparto;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntradaRepository;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoEntrada;
import com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.PasoIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaDocumento;
import com.puntotres.packinglist.propuestas.persistence.PropuestaDocumentoRepository;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;
import com.puntotres.packinglist.testutil.FotosDePrueba;

/**
 * Lo que pasa con una entrada desde que llega hasta que tiene sus propuestas,
 * con una IA de mentira: ningún test llama a Claude. El hilo de las propuestas
 * corre de verdad; cada test espera a que termine.
 */
@SpringBootTest
@Import(DoblesPropuestas.class)
class ProcesadorEntradasTest {

    @Autowired
    private Propuestas servicio;

    @Autowired
    private ProcesadorEntradas procesador;

    @Autowired
    private LectorIaFalso ia;

    @Autowired
    private AjustesIa ajustes;

    @Autowired
    private DoblesPropuestas.Terminadas terminadas;

    @Autowired
    private EntradaPropuestaRepository entradas;

    @Autowired
    private DocumentoEntradaRepository documentos;

    @Autowired
    private PropuestaIaRepository propuestas;

    @Autowired
    private PropuestaDocumentoRepository enlaces;

    @Autowired
    private LlamadaIaRepository llamadas;

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("tipoFalsoDeLaApp")
    private TipoFalso tipoDeLaApp;

    @Autowired
    private Usuarios usuarios;

    @BeforeEach
    void iaDePartida() {
        DoblesPropuestas.esperar(procesador);
        ia.reiniciar();
    }

    @Test
    void conTipoFijadoNoSeClasificaYCadaElementoEsUnaPropuesta() {
        ia.extractor = (material, tipo) -> """
                {"elementos": [{"documentos": [1], "nombre": "UNO"}, {"documentos": [2], "nombre": "DOS"}]}""";

        Long id = recibir("Fwd: dos cosas", TIPO, "para AMI, temporada SS27",
                new Adjunto("uno.pdf", "application/pdf", pdf(1)), new Adjunto("dos.pdf", "application/pdf", pdf(2)));

        assertEquals(EstadoEntrada.LEIDA, entrada(id).getEstado());
        assertEquals(1, ia.llamadas.size(), "con el tipo fijado no se pregunta al clasificador");
        assertTrue(ia.llamadas.get(0).startsWith("EXTRAER " + TIPO), ia.llamadas.toString());
        assertTrue(ia.llamadas.get(0).endsWith("docs=[1, 2]"), ia.llamadas.toString());
        assertEquals("para AMI, temporada SS27", ia.materiales.get(0).instruccion(),
                "la indicación de quien manda va aparte del material");

        List<PropuestaIa> suyas = propuestas.findByEntradaIdOrderById(id);
        assertEquals(List.of("Falso FALSO UNO", "Falso FALSO DOS"), suyas.stream().map(PropuestaIa::getTitulo).toList());
        assertTrue(suyas.stream().allMatch(p -> TIPO.equals(p.getTipo()) && p.getEstado() == EstadoPropuesta.PENDIENTE));
        assertTrue(suyas.get(0).getDatos().contains("para AMI, temporada SS27"), "el casado recibe la indicación");
        List<DocumentoEntrada> suyos = documentos.findByEntradaIdOrderById(id);
        assertEquals(List.of(suyos.get(0).getId()), documentosDe(suyas.get(0)), "cada propuesta, con su documento");
        assertEquals(List.of(suyos.get(1).getId()), documentosDe(suyas.get(1)));
        assertTrue(terminadas.ids.contains(id), "al terminar se avisa a quien escuche");
    }

    @Test
    void sinTipoClasificaLaIaYSinRepartoQuedaSinClasificar() {
        Long sinReparto = recibir("Fwd: listino prezzi", null, null, new Adjunto("listino.pdf", "application/pdf",
                pdf(1)));

        List<PropuestaIa> suyas = propuestas.findByEntradaIdOrderById(sinReparto);
        assertEquals(1, suyas.size(), "una entrada nunca desaparece: da una propuesta sin clasificar");
        assertNull(suyas.get(0).getTipo());
        assertEquals("«Fwd: listino prezzi»", suyas.get(0).getTitulo());
        assertEquals(1, documentosDe(suyas.get(0)).size());
        assertEquals(1, ia.llamadas.size());
        assertTrue(ia.llamadas.get(0).startsWith("CLASIFICAR "), ia.llamadas.toString());

        ia.reiniciar();
        ia.clasificador = material -> List.of(new Reparto(TIPO, List.of(2)), new Reparto("NO_EXISTE", List.of(1)));
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [2], \"nombre\": \"CLASIFICADA\"}]}";
        Long conReparto = recibir("Fwd: dos adjuntos", null, null, new Adjunto("otra-cosa.pdf", "application/pdf",
                pdf(1)), new Adjunto("la-buena.pdf", "application/pdf", pdf(1)));

        assertEquals(2, ia.llamadas.size(), "un tipo que no existe no se extrae");
        assertTrue(ia.llamadas.get(1).startsWith("EXTRAER " + TIPO) && ia.llamadas.get(1).endsWith("docs=[2]"),
                "al tipo solo se le mandan los documentos que el clasificador le dio: " + ia.llamadas);
        assertEquals(List.of("Falso FALSO CLASIFICADA"),
                propuestas.findByEntradaIdOrderById(conReparto).stream().map(PropuestaIa::getTitulo).toList());
    }

    @Test
    void sinIaLaEntradaSeGuardaYLaPropuestaNaceVacia() {
        ia.disponible = false;

        Long conTipo = recibir("sin ia con tipo", TIPO, null, new Adjunto("ficha.pdf", "application/pdf", pdf(1)));
        Long sinTipo = recibir("sin ia sin tipo", null, null, new Adjunto("ficha.pdf", "application/pdf", pdf(1)));

        assertTrue(ia.llamadas.isEmpty());
        assertEquals(EstadoEntrada.LEIDA, entrada(conTipo).getEstado(), "sin IA no es un error");
        assertTrue(entrada(conTipo).getAvisos().contains("no está configurada"));
        PropuestaIa vacia = propuestas.findByEntradaIdOrderById(conTipo).get(0);
        assertEquals(TIPO, vacia.getTipo());
        assertEquals("{\"nombre\":\"\"}", vacia.getDatos(), "el formulario en blanco del tipo, para rellenarlo a mano");
        assertEquals(1, documentosDe(vacia).size(), "con el documento al lado");
        assertNull(propuestas.findByEntradaIdOrderById(sinTipo).get(0).getTipo());
    }

    @Test
    void masDeTreintaElementosSeCortanYSeAvisa() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [" + IntStream.rangeClosed(1, 33)
                .mapToObj(i -> "{\"documentos\": [1], \"nombre\": \"N" + i + "\"}")
                .collect(Collectors.joining(",")) + "]}";

        Long id = recibir("catálogo entero", TIPO, null, new Adjunto("catalogo.pdf", "application/pdf", pdf(3)));

        assertEquals(30, propuestas.findByEntradaIdOrderById(id).size());
        String avisos = entrada(id).getAvisos();
        assertTrue(avisos.contains("33") && avisos.contains("3 se han quedado fuera"), avisos);
    }

    @Test
    void unExcelAdjuntoSeGuardaPeroNoSeLee() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [2], \"nombre\": \"CON EXCEL\"}]}";

        Long id = recibir("con excel", TIPO, null,
                new Adjunto("precios.xlsx", "application/vnd.ms-excel", "no soy un pdf".getBytes(StandardCharsets.UTF_8)),
                new Adjunto("ficha.pdf", "application/pdf", pdf(1)));

        assertEquals(2, documentos.findByEntradaIdOrderById(id).size(), "el original se guarda siempre");
        assertTrue(ia.llamadas.get(0).endsWith("docs=[2]"), "al modelo solo va el PDF: " + ia.llamadas);
        assertTrue(entrada(id).getAvisos().contains("precios.xlsx"), entrada(id).getAvisos());
    }

    @Test
    void unPdfIlegibleSeGuardaYSeAvisa() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [3], \"nombre\": \"LEGIBLE\"}]}";

        Long id = recibir("pdf roto", TIPO, null,
                new Adjunto("roto.pdf", "application/pdf", "%PDF-1.4 basura".getBytes(StandardCharsets.UTF_8)),
                new Adjunto("enorme.pdf", "application/pdf", pdf(101)),
                new Adjunto("bueno.pdf", "application/pdf", pdf(1)));

        EntradaPropuesta leida = entrada(id);
        assertEquals(EstadoEntrada.LEIDA, leida.getEstado(), "un PDF que no se abre no tumba la entrada");
        assertTrue(leida.getAvisos().contains("roto.pdf") && leida.getAvisos().contains("no es un PDF"),
                leida.getAvisos());
        assertTrue(leida.getAvisos().contains("enorme.pdf") && leida.getAvisos().contains("101 páginas"),
                leida.getAvisos());
        assertTrue(ia.llamadas.get(0).endsWith("docs=[3]"), ia.llamadas.toString());
        assertEquals(3, documentos.findByEntradaIdOrderById(id).size());
    }

    @Test
    void unLogoDeFirmaSeIgnoraYUnaFotoSeMandaReducida() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [2], \"nombre\": \"CON FOTO\"}]}";

        Long id = recibir("con imágenes", TIPO, null,
                new Adjunto("logo.jpg", "image/jpeg", FotosDePrueba.jpeg(120, 60, Color.RED)),
                new Adjunto("piel.jpg", "image/jpeg", FotosDePrueba.jpeg(2400, 1800, Color.ORANGE)),
                new Adjunto("rota.png", "image/png", new byte[] {1, 2, 3}));

        assertTrue(ia.llamadas.get(0).endsWith("docs=[2]"), "el logo de la firma no se manda: " + ia.llamadas);
        assertEquals("image/jpeg", ia.materiales.get(0).documentos().get(0).mime());
        assertTrue(ia.materiales.get(0).documentos().get(0).bytes().length
                < documentos.findByEntradaIdOrderById(id).get(1).getTamano(), "la foto va reducida");
        String avisos = entrada(id).getAvisos();
        assertTrue(avisos.contains("rota.png"), avisos);
        assertFalse(avisos.contains("logo.jpg"), "un logo ignorado no es un aviso: " + avisos);
    }

    @Test
    void indicesDeDocumentoInvalidosNoPierdenDocumentos() {
        ia.extractor = (material, tipo) -> """
                {"elementos": [{"documentos": [7], "nombre": "FUERA"}, {"documentos": [], "nombre": "NINGUNO"}]}""";

        Long id = recibir("índices malos", TIPO, null, new Adjunto("a.pdf", "application/pdf", pdf(1)),
                new Adjunto("b.pdf", "application/pdf", pdf(1)));

        List<Long> todos = documentos.findByEntradaIdOrderById(id).stream().map(DocumentoEntrada::getId).toList();
        for (PropuestaIa propuesta : propuestas.findByEntradaIdOrderById(id)) {
            assertEquals(todos, documentosDe(propuesta), propuesta.getTitulo()
                    + ": sin un documento que valga, se queda con todos los de su reparto");
        }
    }

    @Test
    void unFalloSeReintentaTresVecesYLuegoEsError() {
        ia.fallo = new LecturaFallida("La API no contesta");

        Long id = recibir("falla la api", TIPO, null, new Adjunto("ficha.pdf", "application/pdf", pdf(1)));

        assertEquals(EstadoEntrada.PENDIENTE, entrada(id).getEstado(), "queda para la vuelta siguiente");
        assertEquals(1, entrada(id).getIntentos());
        assertEquals("La API no contesta", entrada(id).getError());
        assertFalse(terminadas.ids.contains(id), "todavía no ha terminado");

        procesador.reintentarPendientes();
        DoblesPropuestas.esperar(procesador);
        assertEquals(EstadoEntrada.PENDIENTE, entrada(id).getEstado());
        assertEquals(2, entrada(id).getIntentos());

        procesador.reintentarPendientes();
        DoblesPropuestas.esperar(procesador);
        assertEquals(EstadoEntrada.ERROR, entrada(id).getEstado(), "al tercer intento, error a la vista");
        assertEquals(3, entrada(id).getIntentos());
        List<PropuestaIa> deRespaldo = propuestas.findByEntradaIdOrderById(id);
        assertEquals(1, deRespaldo.size(), "una entrada que no se pudo leer no es un callejón sin salida: deja una "
                + "propuesta para rellenarla a mano");
        assertEquals(TIPO, deRespaldo.get(0).getTipo(), "del tipo que venía fijado");
        assertEquals("{\"nombre\":\"\"}", deRespaldo.get(0).getDatos());
        assertEquals(1, documentosDe(deRespaldo.get(0)).size(), "con sus documentos al lado");
        assertTrue(terminadas.ids.contains(id));

        procesador.reintentarPendientes();
        DoblesPropuestas.esperar(procesador);
        assertEquals(3, entrada(id).getIntentos(), "una entrada en error no se reintenta sola");
    }

    @Test
    void unModeloQueNoExisteEsErrorAlMomento() {
        ia.fallo = new LecturaFallida("El modelo m-retirado ya no está disponible: elige otro en Ajustes de la IA.",
                null, true);

        Long id = recibir("modelo retirado", TIPO, null, new Adjunto("ficha.pdf", "application/pdf", pdf(1)));

        assertEquals(EstadoEntrada.ERROR, entrada(id).getEstado(), "no se reintenta ni se cambia de modelo en silencio");
        assertEquals(1, entrada(id).getIntentos());
        assertTrue(entrada(id).getError().contains("Ajustes de la IA"));
    }

    @Test
    void cadaLlamadaDejaSusTokensYSuModelo() {
        ia.clasificador = material -> List.of(new Reparto(TIPO, List.of(1)));
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"MEDIDA\"}]}";

        Long id = recibir("para medir", null, null, new Adjunto("ficha.pdf", "application/pdf", pdf(1)));

        List<LlamadaIa> suyas = llamadas.findByEntradaIdAndPruebaFalseOrderById(id);
        assertEquals(List.of(PasoIa.CLASIFICAR, PasoIa.EXTRAER), suyas.stream().map(LlamadaIa::getPaso).toList());
        LlamadaIa clasificar = suyas.get(0);
        assertNull(clasificar.getTipo());
        assertEquals(ajustes.modeloPara(AjustesIa.CLASIFICAR), clasificar.getModelo());
        assertEquals(1_000, clasificar.getTokensEntrada());
        assertEquals(50, clasificar.getTokensSalida());
        LlamadaIa extraer = suyas.get(1);
        assertEquals(TIPO, extraer.getTipo());
        assertEquals(ajustes.modeloPara(TIPO), extraer.getModelo());
        assertEquals(2_000, extraer.getTokensEntrada());
        assertEquals(300, extraer.getTokensSalida());
        assertEquals(2.5, extraer.getSegundos(), 1e-9);
    }

    @Test
    void loQueNoSePuedeRecibirSeRechazaSinGuardarNada() {
        long antes = entradas.count();
        List<Adjunto> once = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            once.add(new Adjunto("f" + i + ".pdf", "application/pdf", new byte[] {1}));
        }

        IllegalArgumentException demasiados = assertThrows(IllegalArgumentException.class,
                () -> servicio.recibir(nueva("once", TIPO, null, once)));
        assertTrue(demasiados.getMessage().contains("10"), demasiados.getMessage());
        IllegalArgumentException pesado = assertThrows(IllegalArgumentException.class,
                () -> servicio.recibir(nueva("pesado", TIPO, null, List.of(new Adjunto("C:\\fichas\\gordo.pdf",
                        "application/pdf", new byte[Propuestas.MAX_BYTES_ADJUNTO + 1])))));
        assertTrue(pesado.getMessage().contains("«gordo.pdf»") && pesado.getMessage().contains("25 MB"),
                pesado.getMessage());
        assertThrows(IllegalArgumentException.class, () -> servicio.recibir(nueva("vacía", TIPO, "  ", List.of())));

        assertEquals(antes, entradas.count());
    }

    @Test
    void elMismoCorreoNoSeGuardaDosVeces() {
        NuevaEntrada correo = new NuevaEntrada(CanalEntrada.CORREO, "<repetido@propuestas.test>", "Marta",
                "marta@propuestas.test", "Fwd: repetido", "cuerpo del correo", null, TIPO, List.of());

        Long primera = servicio.recibir(correo);
        Long segunda = servicio.recibir(correo);
        DoblesPropuestas.esperar(procesador);

        assertEquals(primera, segunda);
        assertEquals(1, ia.llamadas.size(), "y solo se lee una vez");
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void unErrorDefinitivoSinTipoDejaUnaPropuestaSinClasificar() {
        ia.fallo = LecturaFallida.definitiva("El servicio de IA ha rechazado la petición.", null);

        Long id = recibir("rechazada sin tipo", null, null, new Adjunto("ficha.pdf", "application/pdf", pdf(1)));

        assertEquals(EstadoEntrada.ERROR, entrada(id).getEstado());
        assertEquals(1, entrada(id).getIntentos(), "un rechazo no se reintenta: saldría lo mismo y se pagaría otra vez");
        List<PropuestaIa> deRespaldo = propuestas.findByEntradaIdOrderById(id);
        assertEquals(1, deRespaldo.size());
        assertNull(deRespaldo.get(0).getTipo(), "sin tipo fijado, sin clasificar: se elige a mano");
        assertEquals(1, documentosDe(deRespaldo.get(0)).size());
    }

    @Test
    void unPdfProtegidoSeGuardaPeroNoSeManda() throws Exception {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [2], \"nombre\": \"EL ABIERTO\"}]}";

        Long id = recibir("pdf protegido", TIPO, null,
                new Adjunto("protegido.pdf", "application/pdf", pdfProtegido()),
                new Adjunto("abierto.pdf", "application/pdf", pdf(1)));

        assertEquals(EstadoEntrada.LEIDA, entrada(id).getEstado(), "un PDF protegido no tumba la entrada");
        assertTrue(ia.llamadas.get(0).endsWith("docs=[2]"), "la API no admite PDF cifrados: no se le manda: "
                + ia.llamadas);
        assertTrue(entrada(id).getAvisos().contains("protegido.pdf") && entrada(id).getAvisos().contains("protegido"),
                entrada(id).getAvisos());
    }

    @Test
    void unaFotoDeMovilTumbadaSeMandaEnderezada() throws Exception {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"CON FOTO DE MOVIL\"}]}";
        byte[] tumbada = FotosDePrueba.conOrientacionExif(FotosDePrueba.jpeg(800, 400, Color.ORANGE), 6);

        recibir("foto de móvil", TIPO, null, new Adjunto("movil.jpg", "image/jpeg", tumbada));

        java.awt.image.BufferedImage mandada = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                ia.materiales.get(0).documentos().get(0).bytes()));
        assertTrue(mandada.getHeight() > mandada.getWidth(), "la orientación del móvil se aplica antes de mandarla: "
                + mandada.getWidth() + "x" + mandada.getHeight());
    }

    @Test
    void unaEntradaPendienteQueNadieEncoloSeRecogeEnLaVueltaSiguiente() {
        // Lo que deja un «Reintentar» pulsado justo mientras la entrada termina: PENDIENTE, con los
        // intentos a cero y fuera de la cola. Sin esto se quedaba «Leyendo…» hasta reiniciar.
        Long id = entradas.save(new EntradaPropuesta(CanalEntrada.FICHERO, null, null, null, "se quedó colgada",
                "texto suelto", null, null)).getId();

        procesador.reintentarPendientes();
        DoblesPropuestas.esperar(procesador);

        assertEquals(EstadoEntrada.LEIDA, entrada(id).getEstado());
    }

    /** Un PDF de una página con contraseña de propietario (restricción de copia e impresión): se abre sin clave, pero va cifrado. */
    // --- El envío directo: sin IA y sin bandeja ---

    @Test
    void unaEntradaDirectaSeEnviaSinIaYQuedaAceptadaANombreDeQuienLaManda() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        int antes = tipoDeLaApp.directos.size();

        Long id = recibirDirecta("Fwd: directa que sale", "haz esto tal cual", marta.getId());

        assertTrue(ia.llamadas.isEmpty(), "el envío directo no gasta IA: " + ia.llamadas);
        assertEquals(antes + 1, tipoDeLaApp.directos.size());
        assertTrue(tipoDeLaApp.directos.get(antes).endsWith("haz esto tal cual"), "con el texto literal");
        assertEquals(EstadoEntrada.LEIDA, entrada(id).getEstado());
        PropuestaIa enviada = propuestas.findByEntradaIdOrderById(id).get(0);
        assertEquals(EstadoPropuesta.ACEPTADA, enviada.getEstado(), "queda en el historial como ya aceptada");
        assertTrue(enviada.getResultado().startsWith("falso:directo-"), enviada.getResultado());
        assertEquals(marta.getId(), enviada.getResueltaPor(), "a nombre de quien la mandó");
        assertEquals(1, documentosDe(enviada).size(), "con sus documentos");
        assertTrue(terminadas.ids.contains(id), "y se avisa de que ha terminado, para contestar al remitente");
    }

    @Test
    void siElEnvioDirectoNoPuedeSerQuedaComoPropuestaConElMotivoALaVista() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        int antes = tipoDeLaApp.directos.size();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"LEIDA\"}]}";

        Long id = recibirDirecta("Fwd: directa con duda", "DUDA: no se sabe cuál", marta.getId());

        assertEquals(antes, tipoDeLaApp.directos.size(), "no se ha enviado nada");
        PropuestaIa propuesta = propuestas.findByEntradaIdOrderById(id).get(0);
        assertEquals(EstadoPropuesta.PENDIENTE, propuesta.getEstado(), "sigue el camino de todas: a esperar a alguien");
        assertEquals(1, ia.llamadas.size(), "y entonces sí se lee con la IA");
        assertTrue(entrada(id).getAvisos().contains("No se ha enviado directamente: no está claro a qué se refiere"),
                entrada(id).getAvisos());
        assertFalse(entrada(id).isDirecta(), "y ya no se vuelve a intentar: se le ha dicho que quedaba como propuesta");
    }

    @Test
    void sinSaberQuienLaMandaNoHayEnvioDirecto() {
        int antes = tipoDeLaApp.directos.size();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"LEIDA\"}]}";

        Long id = recibirDirecta("directa de nadie", "haz esto", null);

        assertEquals(antes, tipoDeLaApp.directos.size());
        assertFalse(entrada(id).isDirecta(), "un fichero soltado en el menú, que no tiene login, nunca es directo");
        assertEquals(EstadoPropuesta.PENDIENTE, propuestas.findByEntradaIdOrderById(id).get(0).getEstado());
    }

    @Test
    void unaDirectaQueRevientaNoSeVuelveAIntentarAlReintentar() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        int antes = tipoDeLaApp.directos.size();

        Long id = recibirDirecta("Fwd: directa que revienta", "REVIENTA y luego haz esto", marta.getId());

        assertEquals(antes, tipoDeLaApp.directos.size());
        assertFalse(entrada(id).isDirecta(), "se intenta una sola vez, acabe como acabe: a la persona ya se le ha "
                + "dicho que no salió, y un «Reintentar» posterior no puede mandarla por su cuenta");
    }

    private Long recibirDirecta(String asunto, String instruccion, Long solicitanteId) {
        Long id = servicio.recibir(new NuevaEntrada(CanalEntrada.CORREO, null, "Marta", null, asunto, null,
                instruccion, DoblesPropuestas.TIPO_APP, List.of(new Adjunto("uno.pdf", "application/pdf", pdf(1))),
                solicitanteId, true));
        DoblesPropuestas.esperar(procesador);
        return id;
    }

    private static byte[] pdfProtegido() throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument documento = new org.apache.pdfbox.pdmodel.PDDocument();
             java.io.ByteArrayOutputStream salida = new java.io.ByteArrayOutputStream()) {
            documento.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            documento.protect(new org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy("propietario", "",
                    new org.apache.pdfbox.pdmodel.encryption.AccessPermission()));
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    // --- Ayudas ---

    private Long recibir(String asunto, String tipo, String instruccion, Adjunto... adjuntos) {
        Long id = servicio.recibir(nueva(asunto, tipo, instruccion, List.of(adjuntos)));
        DoblesPropuestas.esperar(procesador);
        return id;
    }

    private static NuevaEntrada nueva(String asunto, String tipo, String instruccion, List<Adjunto> adjuntos) {
        return new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, asunto, null, instruccion, tipo, adjuntos);
    }

    private EntradaPropuesta entrada(Long id) {
        return entradas.findById(id).orElseThrow();
    }

    private List<Long> documentosDe(PropuestaIa propuesta) {
        return enlaces.findByPropuestaIdOrderByDocumentoId(propuesta.getId()).stream()
                .map(PropuestaDocumento::getDocumentoId).toList();
    }
}
