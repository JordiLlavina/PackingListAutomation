package com.puntotres.packinglist.propuestas.correo;

import static com.puntotres.packinglist.propuestas.DoblesPropuestas.TIPO;
import static com.puntotres.packinglist.propuestas.DoblesPropuestas.pdf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.propuestas.DoblesPropuestas;
import com.puntotres.packinglist.propuestas.EntradaProcesada;
import com.puntotres.packinglist.propuestas.LectorIaFalso;
import com.puntotres.packinglist.propuestas.ProcesadorEntradas;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.correo.Buzon.Carpeta;
import com.puntotres.packinglist.propuestas.ia.LecturaFallida;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoEntrada;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;

/**
 * El canal de correo, con un buzón y una IA de mentira: quién puede reenviar,
 * qué se entiende de lo que escribe encima, y que un correo no se lee dos
 * veces ni se contesta a quien no debe. Los correos son de
 * {@code …@propuestas.test} y cada test usa sus propios identificadores.
 */
@SpringBootTest
@Import(DoblesPropuestas.class)
class CanalCorreoTest {

    private static final String DESPACHO = "canal-despacho@propuestas.test";

    private static final String REENVIADO = """

            ________________________________
            De: Luca Rossi <luca@conceria.test>
            Enviado: viernes, 27 de noviembre de 2026 10:31
            Asunto: scheda tecnica

            Buongiorno, in allegato la scheda tecnica.""";

    @Autowired
    private CanalCorreo canal;

    @Autowired
    private BuzonFalso buzon;

    @Autowired
    private LectorIaFalso ia;

    @Autowired
    private ProcesadorEntradas procesador;

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private EntradaPropuestaRepository entradas;

    @Autowired
    private PropuestaIaRepository propuestas;

    @BeforeEach
    void dePartida() {
        DoblesPropuestas.esperar(procesador);
        ia.reiniciar();
        buzon.reiniciar();
        usuario("t13-despacho", "Marta Canal", Rol.DESPACHO, DESPACHO);
        usuario("t13-taller", "Taller Canal", Rol.TALLER, "canal-taller@propuestas.test");
    }

    @Test
    void unRemitenteQueNoEsUsuarioSeRechazaSinLlamarALaIa() {
        buzon.bandeja.add(correo("rechazado-1", "desconocido@fuera.test", "Fwd: no me conocen", "Piel" + REENVIADO));

        sondear();

        assertEquals(Carpeta.RECHAZADOS, buzon.movidos.get("rechazado-1"));
        assertTrue(buzon.descargas.isEmpty(), "de quien no puede reenviar no se baja ni un adjunto");
        assertTrue(entradas.findByIdMensaje("<rechazado-1@propuestas.test>").isEmpty(), "no se guarda nada");
        assertTrue(ia.llamadas.isEmpty(), "ni se gasta IA");
        assertTrue(buzon.enviados.isEmpty(), "ni se contesta: a quien no se conoce no se le dice nada");
    }

    @Test
    void unUsuarioDelTallerNoPuedeReenviar() {
        buzon.bandeja.add(correo("rechazado-2", "canal-taller@propuestas.test", "Fwd: del taller", "Piel" + REENVIADO));

        sondear();

        assertEquals(Carpeta.RECHAZADOS, buzon.movidos.get("rechazado-2"));
        assertTrue(entradas.findByIdMensaje("<rechazado-2@propuestas.test>").isEmpty());
    }

    @Test
    void laPalabraClaveFijaElTipoYElRestoEsInstruccion() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"DEL CORREO\"}]}";
        buzon.bandeja.add(correo("clave-1", "  Canal-Despacho@Propuestas.Test ", "Fwd: scheda tecnica",
                "Cosa Falsa\npara AMI, temporada SS27" + REENVIADO));

        sondear();

        EntradaPropuesta entrada = entradas.findByIdMensaje("<clave-1@propuestas.test>").orElseThrow();
        assertEquals(CanalEntrada.CORREO, entrada.getCanal());
        assertEquals(TIPO, entrada.getTipoPedido(), "la primera línea es la palabra clave de ese tipo");
        assertEquals("para AMI, temporada SS27", entrada.getInstruccion(), "el resto de lo escrito es la indicación");
        assertTrue(entrada.getTexto().contains("Buongiorno") && !entrada.getTexto().contains("para AMI"),
                "y lo reenviado, el material: " + entrada.getTexto());
        assertEquals("Marta Canal", entrada.getSolicitanteNombre());
        assertEquals(DESPACHO, entrada.getSolicitanteCorreo());
        assertEquals(Carpeta.PROCESADOS, buzon.movidos.get("clave-1"));
        assertEquals(1, ia.llamadas.size(), "con palabra clave no se clasifica: " + ia.llamadas);
        assertTrue(ia.llamadas.get(0).startsWith("EXTRAER " + TIPO));
    }

    @Test
    void sinPalabraClaveTodoLoEscritoEsInstruccionYClasificaLaIa() {
        buzon.bandeja.add(correo("sin-clave-1", DESPACHO, "Fwd: otra scheda", "Mira esta para APC" + REENVIADO));

        sondear();

        EntradaPropuesta entrada = entradas.findByIdMensaje("<sin-clave-1@propuestas.test>").orElseThrow();
        assertNull(entrada.getTipoPedido());
        assertEquals("Mira esta para APC", entrada.getInstruccion());
        assertTrue(ia.llamadas.get(0).startsWith("CLASIFICAR "), ia.llamadas.toString());
    }

    @Test
    void sinSeparacionFiableNoHayInstruccionNiPalabraClave() {
        buzon.bandeja.add(correo("sin-cabecera-1", DESPACHO, "scheda pegada",
                "Cosa falsa\nBuongiorno, in allegato la scheda tecnica."));

        sondear();

        EntradaPropuesta entrada = entradas.findByIdMensaje("<sin-cabecera-1@propuestas.test>").orElseThrow();
        assertNull(entrada.getTipoPedido(), "sin saber qué escribió la persona, no se busca palabra clave");
        assertNull(entrada.getInstruccion());
        assertTrue(entrada.getTexto().startsWith("Cosa falsa"), "todo el cuerpo es material");
    }

    @Test
    void elMismoCorreoDosVecesEsUnaSolaEntrada() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"UNA VEZ\"}]}";
        buzon.bandeja.add(correo("repetido-1", DESPACHO, "Fwd: repetido", "Cosa falsa" + REENVIADO));
        buzon.falloAlMover = new BuzonFallido("No se ha podido mover un correo a Procesados (HTTP 503)");

        sondear();

        Long primera = entradas.findByIdMensaje("<repetido-1@propuestas.test>").orElseThrow().getId();
        assertNull(buzon.movidos.get("repetido-1"), "el programa se ha quedado entre guardar y mover");
        assertTrue(canal.estado().error());

        buzon.falloAlMover = null;
        sondear();

        assertEquals(primera, entradas.findByIdMensaje("<repetido-1@propuestas.test>").orElseThrow().getId());
        assertEquals(Carpeta.PROCESADOS, buzon.movidos.get("repetido-1"), "la vuelta siguiente solo lo mueve");
        assertEquals(1, ia.llamadas.size(), "y no se vuelve a leer: " + ia.llamadas);
        assertEquals(1, propuestas.findByEntradaIdOrderById(primera).size());
        assertFalse(canal.estado().error(), "un sondeo bueno borra el aviso del anterior");
    }

    @Test
    void alTerminarSeContestaUnaSolaVezYSoloAlRemitenteValidado() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"\"}]}";
        buzon.bandeja.add(correo("respuesta-1", DESPACHO, "Fwd: para contestar", "Cosa falsa" + REENVIADO));

        sondear();

        assertEquals(1, buzon.enviados.size());
        BuzonFalso.Enviado respuesta = buzon.enviados.get(0);
        assertEquals(DESPACHO, respuesta.para(), "a la dirección del usuario, no a la que venga en el correo");
        assertEquals("Re: Fwd: para contestar", respuesta.asunto());
        assertTrue(respuesta.texto().contains("Falso FALSO") && respuesta.texto().contains("1 aviso que pide revisar"),
                respuesta.texto());
        assertTrue(respuesta.texto().contains("pendiente de aceptar") && respuesta.texto().contains("No se ha "
                + "guardado nada"), respuesta.texto());
        EntradaPropuesta entrada = entradas.findByIdMensaje("<respuesta-1@propuestas.test>").orElseThrow();
        assertNotNull(entrada.getRespondida());

        canal.alTerminar(new EntradaProcesada(entrada.getId()));
        assertEquals(1, buzon.enviados.size(), "volver a leer la entrada no manda otro correo");
    }

    @Test
    void siLaLecturaFallaElRemitenteSeEntera() {
        ia.fallo = LecturaFallida.definitiva("La IA ha rechazado leer estos documentos.", null);
        buzon.bandeja.add(correo("respuesta-2", DESPACHO, "Fwd: que falla", "Cosa falsa" + REENVIADO));

        sondear();

        assertEquals(EstadoEntrada.ERROR, entradas.findByIdMensaje("<respuesta-2@propuestas.test>").orElseThrow()
                .getEstado());
        assertEquals(1, buzon.enviados.size());
        assertTrue(buzon.enviados.get(0).texto().contains("No he podido leer")
                && buzon.enviados.get(0).texto().contains("ha rechazado leer"), buzon.enviados.get(0).texto());
    }

    @Test
    void unAdjuntoDemasiadoGrandeSeContestaYNoSeGuarda() {
        buzon.bandeja.add(new CorreoRecibido("grande-1", "<grande-1@propuestas.test>", "Marta", DESPACHO,
                "Fwd: catálogo entero", "Piel" + REENVIADO, "", LocalDateTime.now()));
        buzon.ficheros.put("grande-1", new AdjuntosCorreo(List.of(), List.of("catalogo.pdf")));

        sondear();

        assertTrue(entradas.findByIdMensaje("<grande-1@propuestas.test>").isEmpty());
        assertEquals(Carpeta.PROCESADOS, buzon.movidos.get("grande-1"));
        assertEquals(1, buzon.enviados.size());
        assertTrue(buzon.enviados.get(0).texto().contains("catalogo.pdf")
                && buzon.enviados.get(0).texto().contains("25 MB"), buzon.enviados.get(0).texto());
    }

    @Test
    void unFalloDelBuzonQuedaEnElEstadoYNoLanza() {
        buzon.falloAlLeer = new BuzonFallido("No se ha podido leer la bandeja de entrada (HTTP 401): Microsoft ha "
                + "rechazado las credenciales (¿ha caducado el secreto del buzón?)");

        canal.sondear();

        EstadoBuzon estado = canal.estado();
        assertTrue(estado.error());
        assertTrue(estado.texto().contains("está fallando") && estado.texto().contains("caducado el secreto"),
                estado.texto());

        buzon.falloAlLeer = null;
        canal.sondear();
        assertFalse(canal.estado().error());
        assertTrue(canal.estado().texto().contains("funciona"), canal.estado().texto());
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void elAvisoDeNoRecibidoNoSeRepiteMientrasNoSePuedaMoverElCorreo() {
        buzon.bandeja.add(new CorreoRecibido("grande-2", "<grande-2@propuestas.test>", "Marta", DESPACHO,
                "Fwd: otro catálogo", "Piel" + REENVIADO, "", LocalDateTime.now()));
        buzon.ficheros.put("grande-2", new AdjuntosCorreo(List.of(), List.of("catalogo.pdf")));
        buzon.falloAlMover = new BuzonFallido("No se ha podido mover un correo a Procesados (HTTP 403)");

        sondear();
        sondear();

        assertTrue(buzon.enviados.isEmpty(), "si no se puede sacar de la bandeja, no se contesta cada minuto: "
                + buzon.enviados);

        buzon.falloAlMover = null;
        sondear();
        sondear();
        assertEquals(1, buzon.enviados.size(), "se contesta una vez, cuando el correo ya está movido");
    }

    @Test
    void unCorreoCuyosAdjuntosNoSeDejanBajarNoBloqueaALosDemas() {
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"EL BUENO\"}]}";
        buzon.bandeja.add(correo("roto-1", DESPACHO, "Fwd: adjunto roto", "Cosa falsa" + REENVIADO));
        buzon.bandeja.add(correo("bueno-1", DESPACHO, "Fwd: el de después", "Cosa falsa" + REENVIADO));
        buzon.adjuntosRotosDe = "roto-1";

        sondear();

        assertTrue(entradas.findByIdMensaje("<roto-1@propuestas.test>").isEmpty());
        assertNull(buzon.movidos.get("roto-1"), "se queda en la bandeja para la vuelta siguiente");
        assertTrue(entradas.findByIdMensaje("<bueno-1@propuestas.test>").isPresent(),
                "el que viene detrás se trata igual: un correo malo no para el buzón entero");
        assertEquals(Carpeta.PROCESADOS, buzon.movidos.get("bueno-1"));
        assertTrue(canal.estado().error(), "y el fallo queda a la vista");
    }

    // --- Ayudas ---

    private void sondear() {
        canal.sondear();
        DoblesPropuestas.esperar(procesador);
    }

    /** Un correo con un PDF adjunto, cuyo identificador de mensaje sale de su id. */
    private CorreoRecibido correo(String id, String de, String asunto, String cuerpo) {
        buzon.ficheros.put(id, new AdjuntosCorreo(List.of(new Adjunto("scheda.pdf", "application/pdf", pdf(1))),
                List.of()));
        return new CorreoRecibido(id, "<" + id + "@propuestas.test>", "Nombre del correo", de, asunto, cuerpo, "",
                LocalDateTime.now());
    }

    /** El usuario con ese login, creándolo la primera vez: la base es la de todos los tests de este contexto. */
    private void usuario(String login, String nombre, Rol rol, String correo) {
        boolean existe = usuarios.todos().stream().map(Usuario::getLogin).anyMatch(login::equalsIgnoreCase);
        if (!existe) {
            usuarios.crear(new Usuarios.Alta(nombre, login, "prueba", rol), correo);
        }
    }
}
