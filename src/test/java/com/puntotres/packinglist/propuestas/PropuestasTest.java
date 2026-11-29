package com.puntotres.packinglist.propuestas;

import static com.puntotres.packinglist.propuestas.DoblesPropuestas.TIPO;
import static com.puntotres.packinglist.propuestas.DoblesPropuestas.pdf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.Propuestas.Detalle;
import com.puntotres.packinglist.propuestas.Propuestas.EntradaVista;
import com.puntotres.packinglist.propuestas.Propuestas.FiltroLista;
import com.puntotres.packinglist.propuestas.Propuestas.NuevaEntrada;
import com.puntotres.packinglist.propuestas.ia.LecturaFallida;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntradaRepository;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoEntrada;
import com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.Extra;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

/**
 * Lo que una persona hace con una propuesta: aceptarla (lo único que escribe
 * en el sistema), descartarla, cambiarle el tipo o reintentar una lectura que
 * falló. Con la IA y el tipo de mentira de {@link DoblesPropuestas}.
 */
@SpringBootTest
@Import(DoblesPropuestas.class)
class PropuestasTest {

    @Autowired
    private Propuestas servicio;

    @Autowired
    private ProcesadorEntradas procesador;

    @Autowired
    private LectorIaFalso ia;

    @Autowired
    private TipoFalso tipoFalso;

    @Autowired
    @Qualifier("tipoFalsoDeLaApp")
    private TipoFalso tipoDeLaApp;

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

    @Test
    void aceptarEscribeYDejaElEnlace() {
        PropuestaIa propuesta = unaPropuesta("para aceptar", "LEIDO");
        int antes = tipoFalso.aceptadas.size();
        ObjectNode corregidos = mapper.createObjectNode().put("nombre", "CORREGIDO");

        String enlace = servicio.aceptar(propuesta.getId(), corregidos,
                List.of(new FotoElegida("foto.jpg", new byte[] {1})));

        assertEquals(antes + 1, tipoFalso.aceptadas.size());
        TipoFalso.Aceptada escrita = tipoFalso.aceptadas.get(antes);
        assertEquals("CORREGIDO", escrita.datos().path("nombre").asText(), "se escribe lo corregido, no lo leído");
        assertEquals(List.of("ficha.pdf"), escrita.documentos(), "con los documentos de la propuesta");
        assertEquals(List.of("foto.jpg"), escrita.fotos());
        assertEquals("/falso/" + (antes + 1), enlace);

        PropuestaIa aceptada = propuestas.findById(propuesta.getId()).orElseThrow();
        assertEquals(EstadoPropuesta.ACEPTADA, aceptada.getEstado());
        assertEquals("falso:" + (antes + 1), aceptada.getResultado());
        assertEquals("{\"nombre\":\"CORREGIDO\"}", aceptada.getDatos(), "lo aceptado queda en el historial");
        assertNotNull(aceptada.getResueltaEn());
        assertEquals(enlace, servicio.detalle(propuesta.getId()).orElseThrow().enlace());
    }

    @Test
    void aceptarDosVecesNoDuplica() {
        PropuestaIa propuesta = unaPropuesta("doble clic", "UNA VEZ");
        int antes = tipoFalso.aceptadas.size();
        servicio.aceptar(propuesta.getId(), null, List.of());

        IllegalStateException segunda = assertThrows(IllegalStateException.class,
                () -> servicio.aceptar(propuesta.getId(), null, List.of()));

        assertTrue(segunda.getMessage().contains("ya está aceptada"), segunda.getMessage());
        assertEquals(antes + 1, tipoFalso.aceptadas.size(), "el segundo clic no escribe nada");
    }

    @Test
    void siAceptarFallaLaPropuestaSiguePendienteYNoSeEscribeNada() {
        PropuestaIa propuesta = unaPropuesta("no vale", "LEIDO");
        int antes = tipoFalso.aceptadas.size();

        IllegalArgumentException fallo = assertThrows(IllegalArgumentException.class,
                () -> servicio.aceptar(propuesta.getId(), mapper.createObjectNode().put("nombre", "NO"), List.of()));

        assertEquals("Ese nombre no vale.", fallo.getMessage());
        PropuestaIa despues = propuestas.findById(propuesta.getId()).orElseThrow();
        assertEquals(EstadoPropuesta.PENDIENTE, despues.getEstado(), "sigue pendiente, para corregirla");
        assertNull(despues.getResultado());
        assertNull(despues.getResueltaEn());
        assertEquals(propuesta.getDatos(), despues.getDatos());
        assertEquals(antes, tipoFalso.aceptadas.size());
    }

    @Test
    void unaSinClasificarNoSeAceptaHastaElegirTipo() {
        Long entrada = recibir("sin tipo que aceptar", null);
        PropuestaIa sinTipo = propuestas.findByEntradaIdOrderById(entrada).get(0);

        IllegalArgumentException fallo = assertThrows(IllegalArgumentException.class,
                () -> servicio.aceptar(sinTipo.getId(), null, List.of()));

        assertTrue(fallo.getMessage().contains("tipo"), fallo.getMessage());
        assertEquals(EstadoPropuesta.PENDIENTE, propuestas.findById(sinTipo.getId()).orElseThrow().getEstado());
    }

    @Test
    void descartarGuardaElMotivoYNoEscribeNada() {
        PropuestaIa propuesta = unaPropuesta("para descartar", "LEIDO");
        int antes = tipoFalso.aceptadas.size();

        servicio.descartar(propuesta.getId(), "  Ya la teníamos  ");

        PropuestaIa descartada = propuestas.findById(propuesta.getId()).orElseThrow();
        assertEquals(EstadoPropuesta.DESCARTADA, descartada.getEstado());
        assertEquals("Ya la teníamos", descartada.getMotivoDescarte());
        assertEquals(antes, tipoFalso.aceptadas.size());
        IllegalStateException tarde = assertThrows(IllegalStateException.class,
                () -> servicio.aceptar(propuesta.getId(), null, List.of()));
        assertTrue(tarde.getMessage().contains("descartada"), tarde.getMessage());
        assertThrows(IllegalStateException.class, () -> servicio.descartar(propuesta.getId(), "otra vez"),
                "redescartar pisaría el motivo");
    }

    @Test
    void soloSeBorraUnaDescartada() {
        PropuestaIa propuesta = unaPropuesta("para borrar", "LEIDO");

        assertThrows(IllegalStateException.class, () -> servicio.borrar(propuesta.getId()));
        servicio.descartar(propuesta.getId(), null);
        servicio.borrar(propuesta.getId());

        assertTrue(propuestas.findById(propuesta.getId()).isEmpty());
        assertTrue(entradas.findById(propuesta.getEntradaId()).isPresent(), "la entrada es el historial: se queda");
        assertEquals(1, documentos.findByEntradaIdOrderById(propuesta.getEntradaId()).size());
    }

    @Test
    void cambiarTipoSinIaDaElFormularioVacio() {
        ia.disponible = false;
        Long entrada = recibir("sin ia, elegir tipo", null);
        PropuestaIa sinTipo = propuestas.findByEntradaIdOrderById(entrada).get(0);
        assertNull(sinTipo.getTipo());

        assertFalse(servicio.cambiarTipo(sinTipo.getId(), TIPO));

        PropuestaIa conTipo = propuestas.findById(sinTipo.getId()).orElseThrow();
        assertEquals(TIPO, conTipo.getTipo(), "la misma propuesta, ya con su tipo");
        assertEquals("{\"nombre\":\"\"}", conTipo.getDatos(), "y el formulario en blanco para rellenarlo a mano");
        assertTrue(ia.llamadas.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiarTipo(sinTipo.getId(), "NO_EXISTE"));
    }

    @Test
    void cambiarTipoConIaVuelveALeerLaEntrada() {
        Long entrada = recibir("con ia, elegir tipo", null);
        PropuestaIa sinTipo = propuestas.findByEntradaIdOrderById(entrada).get(0);
        assertNull(sinTipo.getTipo(), "el clasificador de mentira no la reconoce");
        ia.reiniciar();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"RELEIDA\"}]}";

        assertTrue(servicio.cambiarTipo(sinTipo.getId(), TIPO));
        DoblesPropuestas.esperar(procesador);

        assertTrue(propuestas.findById(sinTipo.getId()).isEmpty(), "la pendiente que había se sustituye");
        List<PropuestaIa> nuevas = propuestas.findByEntradaIdOrderById(entrada);
        assertEquals(List.of("Falso FALSO RELEIDA"), nuevas.stream().map(PropuestaIa::getTitulo).toList());
        assertEquals(TIPO, entradas.findById(entrada).orElseThrow().getTipoPedido());
        assertEquals(1, ia.llamadas.size(), "con el tipo ya fijado no se vuelve a clasificar");
        assertTrue(ia.llamadas.get(0).startsWith("EXTRAER " + TIPO), ia.llamadas.toString());
    }

    @Test
    void reintentarUnaEntradaEnErrorLaVuelveAEncolar() {
        ia.fallo = new LecturaFallida("El modelo m-viejo ya no está disponible.", null, true);
        Long entrada = recibir("para reintentar", TIPO);
        assertEquals(EstadoEntrada.ERROR, entradas.findById(entrada).orElseThrow().getEstado());
        ia.reiniciar();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"AL SEGUNDO\"}]}";

        servicio.reintentar(entrada);
        DoblesPropuestas.esperar(procesador);

        assertEquals(EstadoEntrada.LEIDA, entradas.findById(entrada).orElseThrow().getEstado());
        assertNull(entradas.findById(entrada).orElseThrow().getError());
        assertEquals(1, propuestas.findByEntradaIdOrderById(entrada).size());
        assertThrows(IllegalStateException.class, () -> servicio.reintentar(entrada),
                "una entrada leída no se vuelve a leer con este botón");
    }

    @Test
    void laListaDePendientesEnsenaLasQueEsperanYLasQueHanFallado() {
        long antes = servicio.pendientes();
        PropuestaIa pendiente = unaPropuesta("lista: pendiente", "PENDIENTE");
        PropuestaIa aceptada = unaPropuesta("lista: aceptada", "ACEPTADA");
        servicio.aceptar(aceptada.getId(), null, List.of());
        ia.fallo = new LecturaFallida("No se pudo", null, true);
        Long fallida = recibir("lista: fallida", TIPO);

        List<Long> enPendientes = idsDe(servicio.lista(FiltroLista.PENDIENTES));
        assertTrue(enPendientes.contains(pendiente.getEntradaId()));
        assertTrue(enPendientes.contains(fallida), "una entrada que no se pudo leer no se pierde de vista");
        assertFalse(enPendientes.contains(aceptada.getEntradaId()));
        assertEquals(antes + 2, servicio.pendientes(), "una propuesta pendiente y una entrada en error");

        List<EntradaVista> aceptadas = servicio.lista(FiltroLista.ACEPTADAS);
        assertTrue(idsDe(aceptadas).contains(aceptada.getEntradaId()));
        assertFalse(idsDe(aceptadas).contains(pendiente.getEntradaId()));
        EntradaVista suya = aceptadas.stream().filter(v -> v.entrada().getId().equals(aceptada.getEntradaId()))
                .findFirst().orElseThrow();
        assertEquals("«lista: aceptada»", suya.rotulo());
        assertEquals("Falso FALSO", suya.propuestas().get(0).nombreTipo());
        assertTrue(suya.propuestas().get(0).enlace().startsWith("/falso/"));

        List<Long> todas = idsDe(servicio.lista(FiltroLista.TODAS));
        assertTrue(todas.containsAll(List.of(pendiente.getEntradaId(), aceptada.getEntradaId(), fallida)));
        assertTrue(todas.indexOf(fallida) < todas.indexOf(pendiente.getEntradaId()), "la más reciente, primero");
    }

    @Test
    void elDetalleTraeLosAvisosCadaUnoConSuCampo() {
        PropuestaIa propuesta = unaPropuesta("con aviso", "");

        Detalle detalle = servicio.detalle(propuesta.getId()).orElseThrow();

        assertEquals(1, detalle.avisosDe("nombre").size());
        assertTrue(detalle.avisosDe("nombre").get(0).revisar());
        assertTrue(detalle.avisosDe("otro").isEmpty());
        assertEquals(TIPO, detalle.tipo().clave());
        assertEquals(1, detalle.documentos().size());
        assertEquals(detalle.documentosDeLaPropuesta(), java.util.Set.of(detalle.documentos().get(0).id()));
        assertEquals(1, detalle.llamadas().size(), "con qué se leyó");
        assertTrue(servicio.detalle(-1L).isEmpty());
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void dosAceptarALaVezSoloEscribeUno() throws Exception {
        PropuestaIa propuesta = unaPropuesta("dos pestañas a la vez", "CONCURRENTE");
        int antes = tipoFalso.aceptadas.size();
        java.util.concurrent.CountDownLatch salida = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger aceptadas = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger rechazadas = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.ExecutorService dosPestanas = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 2; i++) {
                dosPestanas.submit(() -> {
                    try {
                        salida.await();
                        servicio.aceptar(propuesta.getId(), null, List.of());
                        aceptadas.incrementAndGet();
                    } catch (IllegalStateException | org.springframework.dao.DataAccessException yaAceptada) {
                        rechazadas.incrementAndGet();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            salida.countDown();
            dosPestanas.shutdown();
            assertTrue(dosPestanas.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            dosPestanas.shutdownNow();
        }

        assertEquals(1, aceptadas.get(), "de dos «Aceptar» a la vez, uno");
        assertEquals(1, rechazadas.get());
        assertEquals(antes + 1, tipoFalso.aceptadas.size(), "y se escribe una sola vez");
    }

    @Test
    void reintentarSustituyeLaPropuestaDeRespaldoYNoLaDuplica() {
        ia.fallo = LecturaFallida.definitiva("La respuesta de la IA se ha cortado por longitud.", null);
        Long entrada = recibir("error con respaldo", TIPO);
        long conError = servicio.pendientes();
        assertEquals(1, propuestas.findByEntradaIdOrderById(entrada).size(), "la de respaldo, para rellenar a mano");
        ia.reiniciar();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"AHORA SI\"}]}";

        servicio.reintentar(entrada);
        DoblesPropuestas.esperar(procesador);

        assertEquals(List.of("Falso FALSO AHORA SI"),
                propuestas.findByEntradaIdOrderById(entrada).stream().map(PropuestaIa::getTitulo).toList(),
                "la de respaldo se sustituye por lo leído: no quedan las dos");
        assertEquals(conError, servicio.pendientes(), "una entrada en error con su propuesta de respaldo cuenta "
                + "una vez, no dos");
    }

    // --- Los tipos de la app de modelos: se aceptan sabiendo quién ---

    @Test
    void unTipoDeLaAppNoSeAceptaSinSaberQuien() {
        PropuestaIa propuesta = unaPropuestaDeLaApp("sin usuario", "DE LA APP");
        int antes = tipoDeLaApp.aceptadas.size();

        IllegalArgumentException rechazo = assertThrows(IllegalArgumentException.class,
                () -> servicio.aceptar(propuesta.getId(), null, List.of()));

        assertTrue(rechazo.getMessage().contains("app de modelos"), rechazo.getMessage());
        assertEquals(antes, tipoDeLaApp.aceptadas.size(), "no se ha escrito nada");
        assertEquals(EstadoPropuesta.PENDIENTE, propuestas.findById(propuesta.getId()).orElseThrow().getEstado(),
                "y sigue pendiente para quien sí tiene usuario");
    }

    @Test
    void aceptarConUsuarioApuntaQuienYLeLlegaAlTipoConLoQueAnade() {
        PropuestaIa propuesta = unaPropuestaDeLaApp("con usuario", "DE MARTA");
        QuienAcepta marta = new QuienAcepta(4242L, "Marta");

        servicio.aceptar(propuesta.getId(), null, List.of(), new ContextoAceptar(marta,
                List.of(new Extra("nota.webm", "audio/webm", new byte[] {1, 2}, 12))));

        PropuestaIa aceptada = propuestas.findById(propuesta.getId()).orElseThrow();
        assertEquals(EstadoPropuesta.ACEPTADA, aceptada.getEstado());
        assertEquals(4242L, aceptada.getResueltaPor(), "queda apuntado quién la aceptó");
        ContextoAceptar llegado = tipoDeLaApp.contextos.get(tipoDeLaApp.contextos.size() - 1);
        assertEquals(marta, llegado.quien());
        assertEquals("nota.webm", llegado.extras().get(0).nombre(), "la nota de voz le llega al tipo");
    }

    @Test
    void descartarApuntaQuienCuandoSeSabe() {
        PropuestaIa propuesta = unaPropuestaDeLaApp("para descartar con usuario", "NO HACE FALTA");

        servicio.descartar(propuesta.getId(), "ya estaba hecho", new QuienAcepta(4243L, "Pau"));

        PropuestaIa descartada = propuestas.findById(propuesta.getId()).orElseThrow();
        assertEquals(EstadoPropuesta.DESCARTADA, descartada.getEstado());
        assertEquals(4243L, descartada.getResueltaPor());
    }

    @Test
    void cambiarElTipoDeLoQuePropusoClaudeNoLoVacia() {
        ObjectNode elemento = mapper.createObjectNode().put("nombre", "DE CLAUDE");
        Long id = servicio.proponer(TIPO, elemento, new QuienAcepta(null, "Marta"), "desde Claude");

        IllegalStateException rechazo = assertThrows(IllegalStateException.class,
                () -> servicio.cambiarTipo(id, DoblesPropuestas.TIPO_APP));

        assertTrue(rechazo.getMessage().contains("Claude"), rechazo.getMessage());
        PropuestaIa sigue = propuestas.findById(id).orElseThrow();
        assertEquals(TIPO, sigue.getTipo());
        assertTrue(sigue.getDatos().contains("DE CLAUDE"), "no hay nada que releer: lo propuesto no se pierde");
    }

    // --- Ayudas ---

    /** Una propuesta pendiente del tipo de mentira que hace de tipo de la app de modelos. */
    private PropuestaIa unaPropuestaDeLaApp(String asunto, String nombre) {
        ia.reiniciar();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"" + nombre + "\"}]}";
        Long entrada = recibir(asunto, DoblesPropuestas.TIPO_APP);
        return propuestas.findByEntradaIdOrderById(entrada).get(0);
    }

    /** Una propuesta pendiente del tipo de mentira, leída de un PDF. */
    private PropuestaIa unaPropuesta(String asunto, String nombre) {
        ia.reiniciar();
        ia.extractor = (material, tipo) -> "{\"elementos\": [{\"documentos\": [1], \"nombre\": \"" + nombre + "\"}]}";
        Long entrada = recibir(asunto, TIPO);
        return propuestas.findByEntradaIdOrderById(entrada).get(0);
    }

    private Long recibir(String asunto, String tipo) {
        Long id = servicio.recibir(new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, asunto, null, null, tipo,
                List.of(new Adjunto("ficha.pdf", "application/pdf", pdf(1)))));
        DoblesPropuestas.esperar(procesador);
        return id;
    }

    private static List<Long> idsDe(List<EntradaVista> lista) {
        return lista.stream().map(vista -> vista.entrada().getId()).toList();
    }
}
