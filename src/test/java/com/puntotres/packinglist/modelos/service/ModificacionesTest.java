package com.puntotres.packinglist.modelos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;

import com.puntotres.packinglist.modelos.ComoUsuario;
import com.puntotres.packinglist.modelos.api.dto.AdjuntoVista;
import com.puntotres.packinglist.modelos.api.dto.DestinoEstado;
import com.puntotres.packinglist.modelos.api.dto.Evento;
import com.puntotres.packinglist.modelos.api.dto.MensajeVista;
import com.puntotres.packinglist.modelos.api.dto.ModificacionDetalle;
import com.puntotres.packinglist.modelos.api.dto.ModificacionResumen;
import com.puntotres.packinglist.modelos.api.dto.ResumenBandeja;
import com.puntotres.packinglist.modelos.persistence.DestinoAplicacion;
import com.puntotres.packinglist.modelos.persistence.Direccion;
import com.puntotres.packinglist.modelos.persistence.EstadoModificacion;
import com.puntotres.packinglist.modelos.persistence.EstadoTranscripcion;
import com.puntotres.packinglist.modelos.persistence.Mensaje;
import com.puntotres.packinglist.modelos.persistence.MensajeRepository;
import com.puntotres.packinglist.modelos.persistence.Modificacion;
import com.puntotres.packinglist.modelos.persistence.ModificacionRepository;
import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.TipoAdjunto;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.persistence.Etapa;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.persistence.TipoArticulo;

/**
 * El ciclo de una modificación en los dos sentidos: avisos del taller,
 * órdenes del despacho, destinos, bandeja y búsqueda. La base de
 * datos es la misma para toda la suite: los modelos de este test se llaman
 * {@code T11-…} y los recuentos de la bandeja se miran como diferencias.
 */
@SpringBootTest
class ModificacionesTest {

    @Autowired
    private Modificaciones modificaciones;

    @Autowired
    private Adjuntos adjuntos;

    @Autowired
    private Modelos modelos;

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private ModeloRepository repositorioModelos;

    @Autowired
    private ModificacionRepository repositorio;

    @Autowired
    private MensajeRepository mensajes;

    @Autowired
    private TransactionTemplate transacciones;

    @Test
    void unAvisoSinFotoNiAudioSeRechaza() {
        Long modeloId = modelo("SINFOTO");

        IllegalArgumentException sinNada = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "MANO_OBRA", List.of()),
                        taller()));
        assertEquals("Hace falta una foto o una nota de voz", sinNada.getMessage());

        AdjuntoNuevo documento = new AdjuntoNuevo(TipoAdjunto.DOCUMENTO, "ficha.pdf", "application/pdf",
                new byte[] {1, 2, 3}, null);
        IllegalArgumentException soloDocumento = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "MANO_OBRA",
                        List.of(documento)), taller()));
        assertEquals("Hace falta una foto o una nota de voz", soloDocumento.getMessage());

        IllegalArgumentException tipoQueNoExiste = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "NOPE",
                        List.of(foto())), taller()));
        assertEquals("No existe el tipo de cambio NOPE", tipoQueNoExiste.getMessage());

        assertTrue(repositorio.findAll().stream().noneMatch(m -> m.getModeloId().equals(modeloId)),
                "un aviso rechazado no deja nada guardado");
    }

    @Test
    void unAvisoConAudioNaceNuevoFueraDeLaColaYConLosDosDestinos() {
        Long modeloId = modelo("AUDIO");

        Modificacion aviso = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "MANO_OBRA",
                List.of(audio(30))), taller());

        ModificacionDetalle detalle = modificaciones.detalle(aviso.getId());
        ModificacionResumen resumen = detalle.resumen();
        assertEquals(EstadoModificacion.NUEVA, resumen.estado());
        assertFalse(resumen.urgente());
        assertNull(resumen.posicionCola(), "un aviso del taller no entra en la cola");
        assertEquals(Etapa.PRODUCCION, resumen.etapa(), "la etapa del modelo, para filtrar");
        assertEquals(Direccion.TALLER_A_DESPACHO, resumen.direccion());
        assertEquals("MANO_OBRA", resumen.tipoCambio());
        assertEquals("Mano de obra", resumen.tipoCambioTexto());
        assertEquals("T11-AUDIO", resumen.modeloReferencia());
        assertEquals("Bolso T11", resumen.modeloNombre());
        assertEquals("AMI", resumen.cliente());
        assertEquals("Prueba Taller", resumen.creadaPor());
        assertNotNull(resumen.creadaEn());
        assertNull(resumen.vistaEn());
        assertEquals(0, resumen.fotos());
        assertEquals(1, resumen.audios());
        assertEquals(30, resumen.duracionAudioSeg(), "cuánto dura la nota de voz del primer mensaje");
        assertEquals(0, resumen.documentos());
        assertEquals(List.of(DestinoAplicacion.ICSUITE, DestinoAplicacion.EXCEL_ESCANDALLOS,
                        DestinoAplicacion.PEDIR_TROQUELES),
                resumen.destinos().stream().map(DestinoEstado::destino).toList());
        assertEquals(List.of("ICSUITE", "Excel de escandallos", "Pedir troqueles"),
                resumen.destinos().stream().map(DestinoEstado::texto).toList());
        assertEquals(List.of(true, true, false), resumen.destinos().stream().map(DestinoEstado::aplica).toList(),
                "un cambio de mano de obra no pide troqueles: nace con «No aplica»");
        assertTrue(resumen.destinos().stream().allMatch(destino -> destino.hechoEn() == null));

        assertEquals(1, detalle.mensajes().size());
        MensajeVista primero = detalle.mensajes().get(0);
        assertEquals("", primero.texto());
        assertEquals("Prueba Taller", primero.autor());
        assertEquals(Rol.TALLER, primero.rolAutor());
        assertEquals(1, primero.adjuntos().size());
        AdjuntoVista nota = primero.adjuntos().get(0);
        assertEquals(TipoAdjunto.AUDIO, nota.tipo());
        assertEquals(30, nota.duracionSeg());
        // Nace PENDIENTE y la transcripción corre aparte, en su hilo (TranscripcionService): en los tests no hay
        // Azure, así que según llegue ese hilo ya puede estar en NO_APLICA. Lo que no puede es quedarse sin estado.
        assertTrue(Set.of(EstadoTranscripcion.PENDIENTE, EstadoTranscripcion.NO_APLICA)
                .contains(nota.estadoTranscripcion()), String.valueOf(nota.estadoTranscripcion()));

        Evento evento = modelos.ficha(modeloId).lineaTiempo().stream()
                .filter(e -> "MODIFICACION".equals(e.tipo()))
                .findFirst()
                .orElseThrow();
        assertEquals("Aviso: Mano de obra", evento.texto());
        assertEquals("Prueba Taller (taller)", evento.quien());
        assertEquals(aviso.getId(), evento.modificacionId());
        assertEquals(nota.id(), evento.audioAdjuntoId());
        assertEquals("TALLER_A_DESPACHO", evento.direccion(), "decide si en el taller se abre el aviso o la orden");
        assertEquals("NUEVA", evento.estado(), "el punto del historial dice si la modificación sigue abierta");
    }

    @Test
    void marcarLosDosDestinosLoPasaAHechaSolo() {
        Modificacion aviso = avisoConFoto("DESTINOS");

        modificaciones.marcarVista(aviso.getId(), taller());
        assertEquals(EstadoModificacion.NUEVA, estado(aviso), "el taller no es quien recibe sus avisos");
        modificaciones.marcarVista(aviso.getId(), despacho());
        assertEquals(EstadoModificacion.VISTA, estado(aviso));
        assertNotNull(modificaciones.detalle(aviso.getId()).resumen().vistaEn());

        assertThrows(AccessDeniedException.class, () -> modificaciones.marcarDestino(aviso.getId(),
                DestinoAplicacion.ICSUITE, true, true, taller()));

        modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.ICSUITE, true, true, despacho());
        ModificacionResumen enCurso = modificaciones.detalle(aviso.getId()).resumen();
        assertEquals(EstadoModificacion.EN_CURSO, enCurso.estado());
        DestinoEstado icsuite = enCurso.destinos().get(0);
        assertNotNull(icsuite.hechoEn());
        assertEquals("Prueba Despacho", icsuite.hechoPor());
        assertNull(enCurso.hechaEn());

        modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.EXCEL_ESCANDALLOS, true, true, despacho());
        ModificacionResumen hecha = modificaciones.detalle(aviso.getId()).resumen();
        assertEquals(EstadoModificacion.HECHA, hecha.estado());
        assertEquals("Prueba Despacho", hecha.hechaPor());
        assertNotNull(hecha.hechaEn());

        // Desmarcar un destino de una hecha la devuelve a en curso.
        modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.EXCEL_ESCANDALLOS, true, false, despacho());
        ModificacionResumen reabierta = modificaciones.detalle(aviso.getId()).resumen();
        assertEquals(EstadoModificacion.EN_CURSO, reabierta.estado());
        assertNull(reabierta.hechaPor());
        assertNull(reabierta.hechaEn());
        assertNull(reabierta.destinos().get(1).hechoEn());
    }

    @Test
    void unDestinoQueNoAplicaNoHaceFalta() {
        Modificacion aviso = avisoConFoto("NOAPLICA");

        modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.ICSUITE, false, false, despacho());
        assertEquals(EstadoModificacion.NUEVA, estado(aviso), "decir dónde no aplica no es hacer nada");
        assertFalse(modificaciones.detalle(aviso.getId()).resumen().destinos().get(0).aplica());

        modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.EXCEL_ESCANDALLOS, true, true, despacho());
        assertEquals(EstadoModificacion.HECHA, estado(aviso));

        Modificacion otro = avisoConFoto("NINGUNO");
        modificaciones.marcarDestino(otro.getId(), DestinoAplicacion.ICSUITE, false, false, despacho());
        modificaciones.marcarDestino(otro.getId(), DestinoAplicacion.EXCEL_ESCANDALLOS, false, false, despacho());
        assertEquals(EstadoModificacion.HECHA, estado(otro), "si no aplica en ningún sitio no queda nada que hacer");
    }

    @Test
    void unaOrdenPasaAVistaAlAbrirlaElTallerYAHechaConSuUsuario() {
        Long modeloId = modelo("ORDEN");

        IllegalArgumentException sinTitulo = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId, null, " ",
                        "texto", List.of()), despacho()));
        assertEquals("Falta el título", sinTitulo.getMessage());

        Modificacion orden = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId,
                "FORNITURAS", "Cambiar asa", "Asa de 2 cm", List.of()), despacho());
        ModificacionDetalle detalle = modificaciones.detalle(orden.getId());
        assertEquals(EstadoModificacion.NUEVA, detalle.resumen().estado());
        assertEquals(Direccion.DESPACHO_A_TALLER, detalle.resumen().direccion());
        assertFalse(detalle.resumen().urgente());
        assertEquals(modificaciones.cola().size(), detalle.resumen().posicionCola(),
                "una orden nueva entra la última de la cola");
        assertEquals("Cambiar asa", detalle.resumen().titulo());
        assertTrue(detalle.resumen().destinos().isEmpty(), "una orden no tiene destinos");
        assertNull(detalle.resumen().duracionAudioSeg(), "sin nota de voz no hay duración");
        assertEquals("Asa de 2 cm", detalle.mensajes().get(0).texto());
        assertThrows(IllegalArgumentException.class, () -> modificaciones.marcarDestino(orden.getId(),
                DestinoAplicacion.ICSUITE, true, true, despacho()));

        modificaciones.marcarVista(orden.getId(), despacho());
        assertEquals(EstadoModificacion.NUEVA, estado(orden), "quien la manda no la ve por abrirla");
        modificaciones.marcarVista(orden.getId(), taller());
        assertEquals(EstadoModificacion.VISTA, estado(orden));

        modificaciones.marcarHecha(orden.getId(), taller());
        ModificacionResumen hecha = modificaciones.detalle(orden.getId()).resumen();
        assertEquals(EstadoModificacion.HECHA, hecha.estado());
        assertEquals("Prueba Taller", hecha.hechaPor());
        assertNotNull(hecha.hechaEn());
        assertNull(hecha.posicionCola(), "una hecha sale de la cola");

        Evento evento = modelos.ficha(modeloId).lineaTiempo().stream()
                .filter(e -> "MODIFICACION".equals(e.tipo()))
                .findFirst()
                .orElseThrow();
        assertEquals("Orden: Cambiar asa", evento.texto());
        assertEquals("Prueba Despacho (despacho)", evento.quien());
        assertNull(evento.audioAdjuntoId());
        assertEquals("HECHA", evento.estado(), "el punto del historial dice si la modificación ya está hecha");
    }

    @Test
    void lasRespuestasDeAntesNoSeEnsenanNiSeCuentanNiSeBuscan() {
        Modificacion aviso = avisoConFoto("RESPUESTA");
        // Una respuesta de cuando había conversación: sigue en la base, pero ya no se lee.
        respuestaDeAntes(aviso, "Mira el T11GATO de la esquina", foto());

        ModificacionDetalle detalle = modificaciones.detalle(aviso.getId());
        assertEquals(1, detalle.mensajes().size(), "solo el cuerpo");
        assertEquals(Rol.TALLER, detalle.mensajes().get(0).rolAutor());
        assertEquals(1, detalle.resumen().fotos(), "la foto de la respuesta no cuenta");
        assertTrue(modificaciones.listar(filtroTexto("t11gato"), despacho()).isEmpty(),
                "el texto de la respuesta no se busca");
    }

    @Test
    void unaDescartadaNoSeMarcaHecha() {
        Modificacion aviso = avisoConFoto("DESCARTE");

        assertThrows(AccessDeniedException.class, () -> modificaciones.descartar(aviso.getId(), "no", taller()));
        IllegalArgumentException sinMotivo = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.descartar(aviso.getId(), " ", despacho()));
        assertEquals("Hace falta el motivo", sinMotivo.getMessage());

        modificaciones.descartar(aviso.getId(), "Duplicado del de ayer", despacho());
        ModificacionDetalle descartada = modificaciones.detalle(aviso.getId());
        assertEquals(EstadoModificacion.DESCARTADA, descartada.resumen().estado());
        assertEquals("Duplicado del de ayer", descartada.motivoDescarte());

        IllegalArgumentException urgente = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.marcarUrgente(aviso.getId(), true, despacho()));
        assertEquals("Solo una orden para el taller puede ser urgente", urgente.getMessage());
        IllegalArgumentException hecha = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.marcarHecha(aviso.getId(), despacho()));
        assertEquals("La modificación está descartada", hecha.getMessage());
        IllegalArgumentException destino = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.ICSUITE, true, true,
                        despacho()));
        assertEquals("La modificación está descartada", destino.getMessage());

        Modificacion otra = avisoConFoto("HECHA");
        modificaciones.marcarHecha(otra.getId(), despacho());
        assertTrue(modificaciones.detalle(otra.getId()).resumen().destinos().stream()
                .allMatch(d -> d.aplica() == (d.hechoEn() != null)),
                "el atajo marca hechos todos los destinos que aplican, y solo esos (pedir troqueles no aplica aquí)");

        // Una orden cerrada ya no está en la cola: no se marca urgente.
        Modificacion orden = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(
                modelo("DESCARTE-O"), null, "Cambiar asa", null, List.of()), despacho());
        modificaciones.descartar(orden.getId(), "Ya no hace falta", despacho());
        IllegalArgumentException cerrada = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.marcarUrgente(orden.getId(), true, despacho()));
        assertEquals("La orden ya está cerrada", cerrada.getMessage());
        assertThrows(AccessDeniedException.class, () -> modificaciones.marcarHecha(avisoConFoto("HECHA-T").getId(),
                taller()));
    }

    @Test
    void unaCerradaNoSeVuelveADescartar() {
        Modificacion descartada = avisoConFoto("REDESCARTE");
        modificaciones.descartar(descartada.getId(), "Duplicado", despacho());
        IllegalArgumentException otraVez = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.descartar(descartada.getId(), "Otro motivo", despacho()));
        assertEquals("La modificación ya está descartada", otraVez.getMessage());
        assertEquals("Duplicado", modificaciones.detalle(descartada.getId()).motivoDescarte());

        Modificacion hecha = avisoConFoto("REDESCARTE-H");
        modificaciones.marcarHecha(hecha.getId(), despacho());
        IllegalArgumentException yaHecha = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.descartar(hecha.getId(), "Tarde", despacho()));
        assertEquals("La modificación ya está hecha", yaHecha.getMessage());
        assertEquals(EstadoModificacion.HECHA, estado(hecha));
    }

    @Test
    void elResumenCuentaNuevasPendientesYUrgentes() {
        ResumenBandeja antes = modificaciones.resumen(despacho());
        ResumenBandeja tallerAntes = modificaciones.resumen(taller());

        avisoConFoto("BANDEJA-1");
        avisoConFoto("BANDEJA-2");
        Modificacion orden = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(
                modelo("BANDEJA-O"), null, "Revisar costura", null, List.of()), despacho());
        modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modelo("BANDEJA-U"), null,
                "Coser el asa", null, true, null, List.of()), despacho());

        ResumenBandeja despues = modificaciones.resumen(despacho());
        assertEquals(antes.nuevas() + 2, despues.nuevas());
        assertEquals(antes.pendientes() + 2, despues.pendientes());
        assertEquals(antes.urgentes() + 1, despues.urgentes(), "el despacho ve las órdenes urgentes abiertas");

        ResumenBandeja tallerDespues = modificaciones.resumen(taller());
        assertEquals(tallerAntes.nuevas() + 2, tallerDespues.nuevas());
        assertEquals(tallerAntes.pendientes() + 2, tallerDespues.pendientes());
        assertEquals(tallerAntes.urgentes() + 1, tallerDespues.urgentes(), "y el taller también");

        modificaciones.marcarVista(orden.getId(), taller());
        assertEquals(tallerAntes.nuevas() + 1, modificaciones.resumen(taller()).nuevas());
        assertEquals(tallerAntes.pendientes() + 2, modificaciones.resumen(taller()).pendientes());
    }

    @Test
    void laBusquedaPorTextoEncuentraLaTranscripcion() {
        Long modeloId = modelo("BUSCA");
        Modificacion conVoz = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "REFUERZOS",
                List.of(audio(20))), taller());
        Modificacion conResumen = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId,
                "REFUERZOS", List.of(audio(20))), taller());
        Long notaId = modificaciones.detalle(conVoz.getId()).mensajes().get(0).adjuntos().get(0).id();
        Long notaResumenId = modificaciones.detalle(conResumen.getId()).mensajes().get(0).adjuntos().get(0).id();

        adjuntos.marcarTranscripcion(notaId, EstadoTranscripcion.HECHA, "Poner el forro de ante t11zorro", null);
        adjuntos.marcarResumen(notaResumenId, "Forro de ante T11LINCE");

        assertEquals(List.of(conVoz.getId()), ids(modificaciones.listar(filtroTexto("T11ZORRO"), despacho())));
        assertEquals(List.of(conResumen.getId()), ids(modificaciones.listar(filtroTexto("t11lince"), despacho())));

        Modificacion orden = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId, null,
                "Cambiar T11TOPO", null, List.of()), despacho());
        assertEquals(List.of(orden.getId()), ids(modificaciones.listar(new Modificaciones.Filtro(null, null, null,
                null, "t11topo"), taller())));
        assertTrue(modificaciones.listar(new Modificaciones.Filtro(Direccion.TALLER_A_DESPACHO, null, null, null,
                "t11topo"), taller()).isEmpty(), "la dirección también filtra");
    }

    @Test
    void losAvisosVanNuevosPrimeroYElMasAntiguoAntesYLasCerradasAlFinal() {
        Long modeloId = modelo("ORDENLISTA");
        Modificacion vistaVieja = aviso(modeloId);
        Modificacion vistaNueva = aviso(modeloId);
        Modificacion hecha = aviso(modeloId);
        Modificacion nueva = aviso(modeloId);
        for (Modificacion m : List.of(vistaVieja, vistaNueva, hecha)) {
            modificaciones.marcarVista(m.getId(), despacho());
        }
        modificaciones.marcarHecha(hecha.getId(), despacho());

        List<Long> orden = ids(modificaciones.listar(new Modificaciones.Filtro(null, null, modeloId, null, null),
                despacho()));
        assertEquals(List.of(nueva.getId(), vistaVieja.getId(), vistaNueva.getId(), hecha.getId()), orden);

        List<Long> soloVistas = ids(modificaciones.listar(new Modificaciones.Filtro(Direccion.TALLER_A_DESPACHO,
                Set.of(EstadoModificacion.VISTA), modeloId, null, null), despacho()));
        assertEquals(List.of(vistaVieja.getId(), vistaNueva.getId()), soloVistas);

        assertTrue(modificaciones.listar(new Modificaciones.Filtro(null, null, modeloId, "APC", null),
                despacho()).isEmpty(), "el modelo es de AMI");
    }

    @Test
    void laColaPoneLasOrdenesUnaDetrasDeOtraYSeReordena() {
        Long modeloId = modelo("COLA");
        Modificacion a = orden(modeloId, "A", null);
        Modificacion b = orden(modeloId, "B", null);
        Modificacion c = orden(modeloId, "C", null);
        assertEquals(List.of(a.getId(), b.getId(), c.getId()), deEste(ids(modificaciones.cola()), a, b, c),
                "cada orden nueva va al final");

        Modificacion d = orden(modeloId, "D", b.getId());
        assertEquals(List.of(a.getId(), d.getId(), b.getId(), c.getId()),
                deEste(ids(modificaciones.cola()), a, b, c, d), "delante de la que se dice");
        assertEquals(List.of(a.getId(), d.getId(), b.getId(), c.getId()),
                ids(modificaciones.listar(new Modificaciones.Filtro(Direccion.DESPACHO_A_TALLER, null, modeloId,
                        null, null), taller())), "la bandeja del taller va en el orden de la cola");

        modificaciones.marcarUrgente(c.getId(), true, despacho());
        ModificacionResumen urgente = modificaciones.detalle(c.getId()).resumen();
        assertTrue(urgente.urgente());
        assertEquals(1, urgente.posicionCola(), "marcarla urgente la sube la primera");
        modificaciones.marcarUrgente(c.getId(), false, despacho());
        assertEquals(1, modificaciones.detalle(c.getId()).resumen().posicionCola(), "quitar la marca no la mueve");

        // Reordenar va con la cola entera: A pasa la última.
        List<Long> nueva = new java.util.ArrayList<>(ids(modificaciones.cola()));
        nueva.remove(a.getId());
        nueva.add(a.getId());
        modificaciones.reordenarCola(nueva, despacho());
        assertEquals(nueva, ids(modificaciones.cola()));
        assertEquals(nueva.size(), modificaciones.detalle(a.getId()).resumen().posicionCola());

        List<Long> sinUna = nueva.subList(1, nueva.size());
        assertThrows(ColaTaller.ColaCambiada.class, () -> modificaciones.reordenarCola(sinUna, despacho()),
                "una cola que no es la que hay no se reordena");
        assertEquals(nueva, ids(modificaciones.cola()), "y no se toca nada");
        assertThrows(AccessDeniedException.class, () -> modificaciones.reordenarCola(nueva, taller()));

        modificaciones.marcarHecha(d.getId(), taller());
        assertFalse(ids(modificaciones.cola()).contains(d.getId()), "una hecha sale de la cola");
        IllegalArgumentException yaNoEsta = assertThrows(IllegalArgumentException.class,
                () -> orden(modeloId, "E", d.getId()));
        assertTrue(yaNoEsta.getMessage().contains("ya no está en la cola"), yaNoEsta.getMessage());
    }

    @Test
    void unaOrdenHechaSinQuererSeVuelveAAbrirLaPrimeraDetrasDeLasUrgentes() {
        Long modeloId = modelo("NOHECHA");
        Modificacion a = orden(modeloId, "A", null);
        Modificacion b = orden(modeloId, "B", null);
        Modificacion c = orden(modeloId, "C", null);
        modificaciones.marcarUrgente(c.getId(), true, despacho());
        modificaciones.marcarHecha(b.getId(), taller());
        assertFalse(ids(modificaciones.cola()).contains(b.getId()));

        modificaciones.marcarNoHecha(b.getId(), taller());

        ModificacionResumen reabierta = modificaciones.detalle(b.getId()).resumen();
        assertEquals(EstadoModificacion.VISTA, reabierta.estado());
        assertNull(recargar(b).getHechaPor(), "olvida quién la dio por hecha");
        assertNull(recargar(b).getHechaEn());
        List<Long> cola = ids(modificaciones.cola());
        int urgentesDelante = 0;
        while (modificaciones.detalle(cola.get(urgentesDelante)).resumen().urgente()) {
            urgentesDelante++;
        }
        assertEquals(urgentesDelante + 1, reabierta.posicionCola(), "la primera detrás de las urgentes");
        assertEquals(List.of(c.getId(), b.getId(), a.getId()), deEste(cola, a, b, c));

        IllegalArgumentException abierta = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.marcarNoHecha(a.getId(), taller()));
        assertEquals("La orden no está hecha", abierta.getMessage());
        Modificacion aviso = avisoConFoto("NOHECHA-AVISO");
        modificaciones.marcarHecha(aviso.getId(), despacho());
        assertThrows(IllegalArgumentException.class, () -> modificaciones.marcarNoHecha(aviso.getId(), taller()));
    }

    @Test
    void unaUrgenteReabiertaVaLaPrimera() {
        Long modeloId = modelo("NOHECHA-URG");
        Modificacion a = orden(modeloId, "A", null);
        modificaciones.marcarUrgente(a.getId(), true, despacho());
        modificaciones.marcarHecha(a.getId(), taller());

        modificaciones.marcarNoHecha(a.getId(), despacho());

        assertEquals(1, modificaciones.detalle(a.getId()).resumen().posicionCola());
    }

    @Test
    void pedirTroquelesSoloAplicaDeEntradaConPatronesOConTroqueles() {
        Long modeloId = modelo("TROQUEL");
        assertTrue(aplicaPedirTroqueles(modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId,
                "MEDIDAS_PATRONES", List.of(foto())), taller())));
        assertTrue(aplicaPedirTroqueles(modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId,
                "MANO_OBRA,TROQUELES", List.of(foto())), taller())));
        Modificacion sinTroqueles = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId,
                "REFUERZOS,OTROS", List.of(foto())), taller());
        assertFalse(aplicaPedirTroqueles(sinTroqueles));

        // Con «No aplica» de entrada no hace falta: los otros dos hechos la cierran.
        modificaciones.marcarDestino(sinTroqueles.getId(), DestinoAplicacion.ICSUITE, true, true, despacho());
        modificaciones.marcarDestino(sinTroqueles.getId(), DestinoAplicacion.EXCEL_ESCANDALLOS, true, true, despacho());
        assertEquals(EstadoModificacion.HECHA, estado(sinTroqueles));
    }

    @Test
    void alCorregirLasRazonesPedirTroquelesSigueALaRegla() {
        Long modeloId = modelo("TROQUEL-EDIT");
        Modificacion aviso = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "MANO_OBRA",
                List.of(foto())), taller());
        modificaciones.marcarDestino(aviso.getId(), DestinoAplicacion.ICSUITE, false, false, despacho());
        assertFalse(aplicaPedirTroqueles(aviso));

        modificaciones.editarAviso(aviso.getId(), new Modificaciones.EdicionAviso("TROQUELES", List.of(), List.of()),
                taller());
        assertTrue(aplicaPedirTroqueles(aviso), "ahora el cambio es de troqueles");
        assertFalse(modificaciones.detalle(aviso.getId()).resumen().destinos().get(0).aplica(),
                "el «No aplica» que puso el despacho en ICSUITE no lo toca la corrección");

        modificaciones.editarAviso(aviso.getId(), new Modificaciones.EdicionAviso("FORNITURAS", List.of(), List.of()),
                taller());
        assertFalse(aplicaPedirTroqueles(aviso));
    }

    private boolean aplicaPedirTroqueles(Modificacion aviso) {
        return modificaciones.detalle(aviso.getId()).resumen().destinos().stream()
                .filter(d -> d.destino() == DestinoAplicacion.PEDIR_TROQUELES)
                .findFirst()
                .orElseThrow()
                .aplica();
    }

    @Test
    void variasRazonesSeGuardanJuntasEnElOrdenDelYmlYSinRepetir() {
        Long modeloId = modelo("RAZONES");
        Modificacion aviso = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId,
                "FORNITURAS, MANO_OBRA,FORNITURAS", List.of(foto())), taller());
        ModificacionResumen resumen = modificaciones.detalle(aviso.getId()).resumen();
        assertEquals("MANO_OBRA,FORNITURAS", resumen.tipoCambio(), "en el orden del yml y sin repetidas");
        assertEquals("Mano de obra · Fornituras", resumen.tipoCambioTexto());

        IllegalArgumentException unaMala = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId,
                        "MANO_OBRA,NOPE", List.of(foto())), taller()));
        assertEquals("No existe el tipo de cambio NOPE", unaMala.getMessage());
        assertThrows(IllegalArgumentException.class, () -> modificaciones.crearAvisoDeTaller(
                new Modificaciones.AvisoTaller(modeloId, " , ", List.of(foto())), taller()), "solo comas es nada");
    }

    @Test
    void elTallerCorrigeSuAvisoMientrasElDespachoNoLoAplicaYVuelveANuevo() {
        Long modeloId = modelo("EDITAR");
        Modificacion aviso = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "MANO_OBRA",
                List.of(foto(), audio(12))), taller());
        modificaciones.marcarVista(aviso.getId(), despacho());
        assertEquals(EstadoModificacion.VISTA, estado(aviso));
        ModificacionDetalle antes = modificaciones.detalle(aviso.getId());
        List<AdjuntoVista> delCuerpo = antes.mensajes().get(0).adjuntos();
        Long laFoto = delCuerpo.stream().filter(a -> a.tipo() == TipoAdjunto.FOTO).findFirst().orElseThrow().id();
        Long elAudio = delCuerpo.stream().filter(a -> a.tipo() == TipoAdjunto.AUDIO).findFirst().orElseThrow().id();
        // Como lo pondría la transcripción (la sentencia pide transacción).
        assertEquals(Integer.valueOf(1), transacciones.execute(t -> repositorio.ponerTituloDeIaSiNoTiene(aviso.getId(),
                Direccion.TALLER_A_DESPACHO, "Título de la IA")));
        assertEquals("Título de la IA", modificaciones.detalle(aviso.getId()).resumen().titulo());

        // Otra razón, se quita la foto, se añade otra y la nota de voz nueva sustituye a la vieja.
        AdjuntoNuevo fotoNueva = new AdjuntoNuevo(TipoAdjunto.FOTO, "otra.png", "image/png", png(12, 12), null);
        modificaciones.editarAviso(aviso.getId(), new Modificaciones.EdicionAviso("FORNITURAS,MANO_OBRA",
                List.of(fotoNueva, audio(7)), List.of(laFoto)), taller());

        ModificacionDetalle despues = modificaciones.detalle(aviso.getId());
        assertEquals("MANO_OBRA,FORNITURAS", despues.resumen().tipoCambio());
        assertEquals(EstadoModificacion.NUEVA, despues.resumen().estado(), "vuelve a nueva: el despacho tiene que mirarlo");
        assertNull(despues.resumen().vistaEn());
        assertNull(despues.resumen().titulo(), "el título de la IA se suelta para que la nota nueva ponga el suyo");
        List<AdjuntoVista> ahora = despues.mensajes().get(0).adjuntos();
        assertEquals(2, ahora.size(), "una foto y una nota: " + ahora);
        assertTrue(ahora.stream().noneMatch(a -> a.id().equals(laFoto) || a.id().equals(elAudio)));
        assertEquals(7, ahora.stream().filter(a -> a.tipo() == TipoAdjunto.AUDIO).findFirst().orElseThrow().duracionSeg());
        assertEquals("otra.jpg", ahora.stream().filter(a -> a.tipo() == TipoAdjunto.FOTO).findFirst().orElseThrow().nombre());

        // Sin tocar las razones ni los adjuntos no cambia nada de eso, pero no puede quedarse sin foto ni nota.
        Long fotoActual = ahora.stream().filter(a -> a.tipo() == TipoAdjunto.FOTO).findFirst().orElseThrow().id();
        Long audioActual = ahora.stream().filter(a -> a.tipo() == TipoAdjunto.AUDIO).findFirst().orElseThrow().id();
        IllegalArgumentException sinNada = assertThrows(IllegalArgumentException.class, () -> modificaciones.editarAviso(
                aviso.getId(), new Modificaciones.EdicionAviso(null, List.of(), List.of(fotoActual, audioActual)),
                taller()));
        assertEquals("Hace falta una foto o una nota de voz", sinNada.getMessage());
        assertEquals(2, modificaciones.detalle(aviso.getId()).mensajes().get(0).adjuntos().size(),
                "la transacción se deshace: siguen los dos");

        // Un adjunto de una respuesta de antes no es del cuerpo y no se puede quitar desde aquí.
        Long deLaRespuesta = respuestaDeAntes(aviso, "", foto());
        IllegalArgumentException ajeno = assertThrows(IllegalArgumentException.class, () -> modificaciones.editarAviso(
                aviso.getId(), new Modificaciones.EdicionAviso(null, List.of(), List.of(deLaRespuesta)), taller()));
        assertTrue(ajeno.getMessage().contains("no es de este aviso"), ajeno.getMessage());

        assertThrows(AccessDeniedException.class, () -> modificaciones.editarAviso(aviso.getId(),
                new Modificaciones.EdicionAviso("OTROS", List.of(), List.of()), despacho()));
    }

    @Test
    void elTallerBorraSuAvisoSoloMientrasNadieLoHaAplicado() {
        Long modeloId = modelo("BORRAR");
        Modificacion aviso = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "OTROS",
                List.of(foto(), audio(5))), taller());
        respuestaDeAntes(aviso, "¿Cuál?", foto());
        assertThrows(AccessDeniedException.class, () -> modificaciones.borrarAviso(aviso.getId(), despacho()));

        modificaciones.borrarAviso(aviso.getId(), taller());
        assertTrue(repositorio.findById(aviso.getId()).isEmpty(), "se borra de verdad");
        assertTrue(modificaciones.listar(new Modificaciones.Filtro(Direccion.TALLER_A_DESPACHO, null, modeloId, null,
                null), taller()).isEmpty());
        assertTrue(modelos.ficha(modeloId).lineaTiempo().stream().noneMatch(e -> "MODIFICACION".equals(e.tipo())),
                "con sus mensajes, adjuntos y destinos: no queda rastro en el historial del modelo");

        Modificacion enCurso = modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "OTROS",
                List.of(foto())), taller());
        modificaciones.marcarDestino(enCurso.getId(), DestinoAplicacion.ICSUITE, true, true, despacho());
        IllegalArgumentException aplicando = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.borrarAviso(enCurso.getId(), taller()));
        assertEquals("El despacho ya está aplicando este aviso: ya no se puede borrar", aplicando.getMessage());
        assertThrows(IllegalArgumentException.class, () -> modificaciones.editarAviso(enCurso.getId(),
                new Modificaciones.EdicionAviso("OTROS", List.of(), List.of()), taller()));

        Modificacion orden = orden(modeloId, "Una orden", null);
        IllegalArgumentException unaOrden = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.borrarAviso(orden.getId(), taller()));
        assertTrue(unaOrden.getMessage().contains("Una orden del despacho"), unaOrden.getMessage());
    }

    @Test
    void laFechaObjetivoEsOpcionalSeCambiaYSoloEnOrdenesAbiertas() {
        Long modeloId = modelo("FECHA");
        Modificacion sinFecha = orden(modeloId, "Sin fecha", null);
        assertNull(modificaciones.detalle(sinFecha.getId()).resumen().fechaObjetivo());

        LocalDate dia = LocalDate.of(2026, 11, 20);
        Modificacion conFecha = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId, null,
                "Con fecha", null, false, null, dia, List.of()), despacho());
        assertEquals(dia, modificaciones.detalle(conFecha.getId()).resumen().fechaObjetivo());

        modificaciones.cambiarFechaObjetivo(sinFecha.getId(), dia.plusDays(3), despacho());
        assertEquals(dia.plusDays(3), modificaciones.detalle(sinFecha.getId()).resumen().fechaObjetivo());
        modificaciones.cambiarFechaObjetivo(sinFecha.getId(), null, despacho());
        assertNull(modificaciones.detalle(sinFecha.getId()).resumen().fechaObjetivo(), "null la quita");

        assertThrows(AccessDeniedException.class,
                () -> modificaciones.cambiarFechaObjetivo(sinFecha.getId(), dia, taller()));
        Modificacion aviso = aviso(modeloId);
        IllegalArgumentException enAviso = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.cambiarFechaObjetivo(aviso.getId(), dia, despacho()));
        assertEquals("Solo una orden para el taller lleva fecha objetivo", enAviso.getMessage());
        modificaciones.marcarHecha(conFecha.getId(), taller());
        IllegalArgumentException cerrada = assertThrows(IllegalArgumentException.class,
                () -> modificaciones.cambiarFechaObjetivo(conFecha.getId(), dia, despacho()));
        assertEquals("La orden ya está cerrada", cerrada.getMessage());
        assertEquals(dia, modificaciones.detalle(conFecha.getId()).resumen().fechaObjetivo(),
                "una hecha conserva la fecha que tenía");
    }

    private Modificacion orden(Long modeloId, String titulo, Long antesDe) {
        return modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId, null, titulo, null,
                false, antesDe, List.of()), despacho());
    }

    /** Solo las de este test, en el orden en que salen (la cola es la de toda la suite). */
    private static List<Long> deEste(List<Long> cola, Modificacion... suyas) {
        Set<Long> ids = java.util.Arrays.stream(suyas).map(Modificacion::getId).collect(
                java.util.stream.Collectors.toSet());
        return cola.stream().filter(ids::contains).toList();
    }

    private Modificacion avisoConFoto(String codigo) {
        return aviso(modelo(codigo));
    }

    private Modificacion aviso(Long modeloId) {
        return modificaciones.crearAvisoDeTaller(new Modificaciones.AvisoTaller(modeloId, "MANO_OBRA", List.of(foto())),
                taller());
    }

    /**
     * Una respuesta del despacho guardada como se guardaban cuando había
     * conversación (hasta noviembre de 2026): un mensaje más con su adjunto.
     * Ya no hay forma de crearla desde la app. Devuelve el id del adjunto.
     */
    private Long respuestaDeAntes(Modificacion modificacion, String texto, AdjuntoNuevo adjunto) {
        Mensaje mensaje = mensajes.save(new Mensaje(modificacion.getId(), despacho().id(), texto,
                LocalDateTime.now().plusSeconds(1)));
        return adjuntos.guardar(mensaje.getId(), adjunto).getId();
    }

    private EstadoModificacion estado(Modificacion modificacion) {
        return recargar(modificacion).getEstado();
    }

    private Modificacion recargar(Modificacion modificacion) {
        return repositorio.findById(modificacion.getId()).orElseThrow();
    }

    private Long modelo(String codigo) {
        return repositorioModelos.save(new Modelo("AMI", "T11-" + codigo, "Bolso T11", TipoArticulo.BOLSO))
                .getId();
    }

    private UsuarioActual taller() {
        return actual(ComoUsuario.usuarioDePrueba(usuarios, Rol.TALLER));
    }

    private UsuarioActual despacho() {
        return actual(ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO));
    }

    private static UsuarioActual actual(Usuario usuario) {
        return new UsuarioActual(usuario.getId(), usuario.getNombre(), usuario.getRol(), null);
    }

    private static Modificaciones.Filtro filtroTexto(String texto) {
        return new Modificaciones.Filtro(Direccion.TALLER_A_DESPACHO, null, null, null, texto);
    }

    private static List<Long> ids(List<ModificacionResumen> resumenes) {
        return resumenes.stream().map(ModificacionResumen::id).toList();
    }

    static AdjuntoNuevo foto() {
        return new AdjuntoNuevo(TipoAdjunto.FOTO, "foto.png", "image/png", png(10, 10), null);
    }

    static AdjuntoNuevo audio(int segundos) {
        return new AdjuntoNuevo(TipoAdjunto.AUDIO, "nota.webm", "audio/webm", new byte[] {26, 69, -33, -93},
                segundos);
    }

    static byte[] png(int ancho, int alto) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB), "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
