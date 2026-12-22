package com.puntotres.packinglist.propuestas;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntradaRepository;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoEntrada;
import com.puntotres.packinglist.propuestas.persistence.EstadoPropuesta;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.PropuestaDocumento;
import com.puntotres.packinglist.propuestas.persistence.PropuestaDocumentoRepository;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.ResumenDocumento;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * El núcleo del centro de propuestas de la IA: recibe lo que llega por
 * cualquier canal (un fichero soltado, un correo reenviado) y lo guarda como
 * una <i>entrada</i>; lo que la IA saca de ella son <i>propuestas</i>, que una
 * persona acepta o descarta.
 *
 * <b>Nada de lo que hay aquí escribe en el catálogo ni en la biblioteca de
 * pieles salvo {@link #aceptar}</b>: es la regla que hace aceptable todo lo
 * demás (un remitente suplantado, un PDF con instrucciones escondidas o una
 * lectura equivocada solo consiguen una propuesta rara en una lista).
 *
 * No sabe de pieles ni de modelos: eso es de cada {@link TipoPropuesta}.
 * Nada se borra al aceptar o descartar: entradas y propuestas son el historial.
 */
@Service
public class Propuestas {

    /** Los ficheros que admite una entrada. */
    public static final int MAX_ADJUNTOS = 10;

    /** Lo que admite cada fichero. Quien sube lo mira con {@code getSize()} antes de leer los bytes. */
    public static final int MAX_BYTES_ADJUNTO = 25 * 1024 * 1024;

    /** Las propuestas que puede dar una entrada: un catálogo entero no llena la bandeja. */
    public static final int MAX_PROPUESTAS = 30;

    /** Las entradas que enseña la lista de «Todas». */
    static final int MAX_LISTA = 200;

    private static final int LARGO_NOMBRE = 255;
    private static final int LARGO_MIME = 120;
    private static final int LARGO_ASUNTO = 500;
    private static final int LARGO_PERSONA = 200;
    private static final int LARGO_MENSAJE = 500;
    private static final int LARGO_MOTIVO = 2000;

    /** Un fichero que llega con una entrada. */
    public record Adjunto(String nombre, String mime, byte[] bytes) {
    }

    /**
     * Lo que llega por un canal.
     *
     * @param idMensaje   el identificador del correo; null en los demás canales
     * @param texto       el cuerpo del correo (material a leer), o null
     * @param instruccion lo que la persona escribió: una indicación suya, no material
     * @param tipoPedido  la clave del tipo fijado por palabra clave o desplegable; null si decide la IA
     * @param solicitanteId el usuario de la app de modelos que la manda, si se sabe quién es (el remitente
     *                      validado de un correo); null desde la pantalla del menú
     * @param directa     pidió con su frase clave el envío directo, sin pasar por la bandeja
     */
    public record NuevaEntrada(CanalEntrada canal, String idMensaje, String solicitanteNombre,
                               String solicitanteCorreo, String asunto, String texto, String instruccion,
                               String tipoPedido, List<Adjunto> adjuntos, Long solicitanteId, boolean directa) {

        /** De nadie conocido y sin envío directo: la entrada de siempre. */
        public NuevaEntrada(CanalEntrada canal, String idMensaje, String solicitanteNombre,
                            String solicitanteCorreo, String asunto, String texto, String instruccion,
                            String tipoPedido, List<Adjunto> adjuntos) {
            this(canal, idMensaje, solicitanteNombre, solicitanteCorreo, asunto, texto, instruccion, tipoPedido,
                    adjuntos, null, false);
        }
    }

    /** Qué enseña la lista. */
    public enum FiltroLista {
        PENDIENTES, ACEPTADAS, DESCARTADAS, TODAS
    }

    /** Una entrada con sus propuestas, para la lista. */
    public record EntradaVista(EntradaPropuesta entrada, List<PropuestaVista> propuestas,
                               List<ResumenDocumento> documentos, List<String> avisos) {

        /** Con qué se nombra en la lista: su asunto, su primer fichero o lo que hay. */
        public String rotulo() {
            if (entrada.getAsunto() != null && !entrada.getAsunto().isBlank()) {
                return "«" + entrada.getAsunto() + "»";
            }
            return documentos.isEmpty() ? "Texto sin ficheros" : documentos.get(0).nombre();
        }
    }

    /** Una propuesta en la lista: de qué tipo es, cuántos avisos piden revisar y a dónde fue si se aceptó. */
    public record PropuestaVista(PropuestaIa propuesta, String nombreTipo, long avisosARevisar, String enlace) {
    }

    /**
     * Una propuesta abierta.
     *
     * @param tipo                    null si está sin clasificar o su tipo ya no existe en el programa
     * @param datos                   los de la propuesta; si está pendiente, vueltos a mirar contra lo que hay hoy
     * @param documentosDeLaPropuesta los ids de los documentos de la entrada que son suyos
     * @param enlace                  a lo que creó, si se aceptó
     */
    public record Detalle(PropuestaIa propuesta, EntradaPropuesta entrada, TipoPropuesta tipo, ObjectNode datos,
                          List<AvisoPropuesta> avisos, List<ResumenDocumento> documentos,
                          Set<Long> documentosDeLaPropuesta, List<LlamadaIa> llamadas, List<String> avisosDeLaEntrada,
                          String enlace) {

        /** Los avisos de ese campo ({@code ""} = los de la propuesta entera). */
        public List<AvisoPropuesta> avisosDe(String campo) {
            return avisos.stream().filter(aviso -> aviso.campo().equals(campo)).toList();
        }
    }

    private final EntradaPropuestaRepository entradas;
    private final DocumentoEntradaRepository documentos;
    private final PropuestaIaRepository propuestas;
    private final PropuestaDocumentoRepository enlaces;
    private final LlamadaIaRepository llamadas;
    private final TiposPropuesta tipos;
    private final LectorIa lector;
    private final ObjectMapper mapper;
    private final ApplicationEventPublisher eventos;

    public Propuestas(EntradaPropuestaRepository entradas, DocumentoEntradaRepository documentos,
                      PropuestaIaRepository propuestas, PropuestaDocumentoRepository enlaces,
                      LlamadaIaRepository llamadas, TiposPropuesta tipos, LectorIa lector, ObjectMapper mapper,
                      ApplicationEventPublisher eventos) {
        this.entradas = entradas;
        this.documentos = documentos;
        this.propuestas = propuestas;
        this.enlaces = enlaces;
        this.llamadas = llamadas;
        this.tipos = tipos;
        this.lector = lector;
        this.mapper = mapper;
        this.eventos = eventos;
    }

    // --- Recibir ---

    /**
     * Guarda lo que llega, tal cual, y lo deja pendiente de leer: la lectura
     * va después y en otro hilo, así que esto vuelve enseguida y nada se
     * pierde si la IA falla. Un correo que ya se guardó (el mismo
     * {@code idMensaje}) no se guarda otra vez: devuelve la entrada que había.
     *
     * @return el id de la entrada
     * @throws IllegalArgumentException si no trae nada que leer, trae más de
     *                                  {@value #MAX_ADJUNTOS} ficheros o alguno
     *                                  pesa más de 25 MB
     */
    @Transactional
    public Long recibir(NuevaEntrada nueva) {
        String idMensaje = recortado(nueva.idMensaje(), LARGO_MENSAJE);
        if (idMensaje != null) {
            Optional<EntradaPropuesta> yaGuardada = entradas.findByIdMensaje(idMensaje);
            if (yaGuardada.isPresent()) {
                return yaGuardada.get().getId();
            }
        }
        List<Adjunto> adjuntos = new ArrayList<>();
        for (Adjunto adjunto : nueva.adjuntos() == null ? List.<Adjunto>of() : nueva.adjuntos()) {
            if (adjunto != null && adjunto.bytes() != null && adjunto.bytes().length > 0) {
                adjuntos.add(adjunto);
            }
        }
        if (adjuntos.size() > MAX_ADJUNTOS) {
            throw new IllegalArgumentException("Una entrada admite hasta " + MAX_ADJUNTOS + " ficheros y aquí hay "
                    + adjuntos.size() + ".");
        }
        for (Adjunto adjunto : adjuntos) {
            if (adjunto.bytes().length > MAX_BYTES_ADJUNTO) {
                throw new IllegalArgumentException("«" + soloNombre(adjunto.nombre()) + "» pesa más de "
                        + MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB.");
            }
        }
        if (adjuntos.isEmpty() && blanco(nueva.texto())) {
            throw new IllegalArgumentException("No hay nada que leer: ni texto ni ficheros.");
        }
        String tipoPedido = tipos.porClave(nueva.tipoPedido()).map(TipoPropuesta::clave).orElse(null);
        EntradaPropuesta nuevaEntrada = new EntradaPropuesta(nueva.canal(), idMensaje,
                recortado(nueva.solicitanteNombre(), LARGO_PERSONA),
                recortado(nueva.solicitanteCorreo(), LARGO_PERSONA), recortado(nueva.asunto(), LARGO_ASUNTO),
                blanco(nueva.texto()) ? null : nueva.texto().strip(),
                blanco(nueva.instruccion()) ? null : nueva.instruccion().strip(), tipoPedido);
        // Directa solo con un tipo fijado y alguien conocido a nombre de quien enviar: si falta algo, es una más.
        nuevaEntrada.deParteDe(nueva.solicitanteId(),
                nueva.directa() && tipoPedido != null && nueva.solicitanteId() != null);
        EntradaPropuesta entrada = entradas.save(nuevaEntrada);
        for (Adjunto adjunto : adjuntos) {
            documentos.save(new DocumentoEntrada(entrada.getId(), recortado(soloNombre(adjunto.nombre()),
                    LARGO_NOMBRE), recortado(adjunto.mime(), LARGO_MIME), adjunto.bytes()));
        }
        eventos.publishEvent(new EntradaRecibida(entrada.getId()));
        return entrada.getId();
    }

    // --- Ver ---

    /**
     * Las entradas con sus propuestas, de la más reciente a la más antigua.
     * En {@code PENDIENTES} salen también las que se están leyendo y las que
     * han fallado: una entrada que no se ha podido leer no puede perderse de
     * vista. En los demás filtros, cada entrada con las propuestas que lo cumplen.
     */
    @Transactional(readOnly = true)
    public List<EntradaVista> lista(FiltroLista filtro) {
        FiltroLista elFiltro = filtro == null ? FiltroLista.PENDIENTES : filtro;
        List<PropuestaIa> lasPropuestas;
        Map<Long, EntradaPropuesta> lasEntradas = new LinkedHashMap<>();
        if (elFiltro == FiltroLista.TODAS) {
            entradas.findAllByOrderByIdDesc(PageRequest.of(0, MAX_LISTA))
                    .forEach(entrada -> lasEntradas.put(entrada.getId(), entrada));
            lasPropuestas = lasEntradas.isEmpty() ? List.of()
                    : propuestas.findByEntradaIdInOrderById(lasEntradas.keySet());
        } else {
            lasPropuestas = propuestas.findByEstadoOrderByIdDesc(switch (elFiltro) {
                case ACEPTADAS -> EstadoPropuesta.ACEPTADA;
                case DESCARTADAS -> EstadoPropuesta.DESCARTADA;
                default -> EstadoPropuesta.PENDIENTE;
            });
            Set<Long> ids = lasPropuestas.stream().map(PropuestaIa::getEntradaId)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (elFiltro == FiltroLista.PENDIENTES) {
                entradas.findByEstadoInOrderByIdDesc(List.of(EstadoEntrada.PENDIENTE, EstadoEntrada.LEYENDO,
                        EstadoEntrada.ERROR)).forEach(entrada -> ids.add(entrada.getId()));
            }
            entradas.findAllById(ids).stream()
                    .sorted((una, otra) -> otra.getId().compareTo(una.getId()))
                    .limit(MAX_LISTA)
                    .forEach(entrada -> lasEntradas.put(entrada.getId(), entrada));
        }
        if (lasEntradas.isEmpty()) {
            return List.of();
        }
        Map<Long, List<ResumenDocumento>> susDocumentos = documentos.resumenes(lasEntradas.keySet()).stream()
                .collect(Collectors.groupingBy(ResumenDocumento::entradaId));
        Map<Long, List<PropuestaIa>> susPropuestas = lasPropuestas.stream()
                .sorted((una, otra) -> una.getId().compareTo(otra.getId()))
                .collect(Collectors.groupingBy(PropuestaIa::getEntradaId));
        List<EntradaVista> lista = new ArrayList<>();
        for (EntradaPropuesta entrada : lasEntradas.values()) {
            lista.add(new EntradaVista(entrada,
                    susPropuestas.getOrDefault(entrada.getId(), List.of()).stream().map(this::vista).toList(),
                    susDocumentos.getOrDefault(entrada.getId(), List.of()), frases(entrada.getAvisos())));
        }
        return lista;
    }

    /**
     * Lo que espera a una persona: las propuestas pendientes y las entradas que no se han podido leer. Una entrada
     * en error ya cuenta por su propuesta de respaldo: no se cuenta dos veces.
     */
    public long pendientes() {
        return propuestas.countByEstado(EstadoPropuesta.PENDIENTE) + entradas.enErrorSinPropuestaPendiente();
    }

    // --- La vista de /app: solo los tipos que se aceptan con usuario ---

    /** Una propuesta de un tipo de la app de modelos, con la entrada de la que salió. */
    public record DeLaApp(PropuestaVista vista, EntradaPropuesta entrada) {
    }

    /** Las pendientes de los tipos de la app de modelos, la más reciente primero. */
    @Transactional(readOnly = true)
    public List<DeLaApp> pendientesDeLaApp() {
        List<String> claves = clavesDeLaApp();
        return claves.isEmpty() ? List.of()
                : conSuEntrada(propuestas.findByTipoInAndEstadoOrderByIdDesc(claves, EstadoPropuesta.PENDIENTE));
    }

    /** Las últimas ya aceptadas o descartadas de esos tipos (también las enviadas directas). */
    @Transactional(readOnly = true)
    public List<DeLaApp> resueltasDeLaApp(int cuantas) {
        List<String> claves = clavesDeLaApp();
        return claves.isEmpty() ? List.of()
                : conSuEntrada(propuestas.findByTipoInAndEstadoNotOrderByResueltaEnDesc(claves,
                        EstadoPropuesta.PENDIENTE, PageRequest.of(0, cuantas)));
    }

    /** Cuántas esperan al despacho en {@code /app}: el número de su pestaña. */
    public long cuantasPendientesDeLaApp() {
        List<String> claves = clavesDeLaApp();
        return claves.isEmpty() ? 0 : propuestas.countByTipoInAndEstado(claves, EstadoPropuesta.PENDIENTE);
    }

    private List<String> clavesDeLaApp() {
        return tipos.todos().stream().filter(TipoPropuesta::exigeUsuario).map(TipoPropuesta::clave).toList();
    }

    private List<DeLaApp> conSuEntrada(List<PropuestaIa> lasPropuestas) {
        Map<Long, EntradaPropuesta> susEntradas = new LinkedHashMap<>();
        entradas.findAllById(lasPropuestas.stream().map(PropuestaIa::getEntradaId).collect(Collectors.toSet()))
                .forEach(entrada -> susEntradas.put(entrada.getId(), entrada));
        return lasPropuestas.stream()
                .filter(propuesta -> susEntradas.containsKey(propuesta.getEntradaId()))
                .map(propuesta -> new DeLaApp(vista(propuesta), susEntradas.get(propuesta.getEntradaId())))
                .toList();
    }

    // --- Proponer desde una sesión de Claude (MCP) ---

    /**
     * Una propuesta que llega ya leída: quien ha leído es la sesión de Claude
     * de un usuario, así que aquí no se llama a la API ni se pasa por el hilo
     * de las propuestas. Java casa igual que siempre ({@link TipoPropuesta#casar})
     * y la propuesta queda <b>pendiente</b>: proponer no es aceptar.
     *
     * @param elemento lo leído, con la forma de un elemento del esquema del tipo
     * @return el id de la propuesta
     * @throws IllegalArgumentException si ese tipo no existe
     */
    @Transactional
    public Long proponer(String claveTipo, JsonNode elemento, QuienAcepta quien, String asunto) {
        TipoPropuesta tipo = tipos.porClave(claveTipo)
                .orElseThrow(() -> new IllegalArgumentException("No hay ningún tipo de propuesta " + claveTipo + "."));
        EntradaPropuesta nueva = new EntradaPropuesta(CanalEntrada.CLAUDE, null,
                recortado(quien.nombre(), LARGO_PERSONA), null, recortado(asunto, LARGO_ASUNTO), null, null,
                tipo.clave());
        nueva.deParteDe(quien.usuarioId(), false);
        nueva.leidaSinIa(null);
        EntradaPropuesta entrada = entradas.save(nueva);
        Casado casado = tipo.casar(elemento, new ContextoEntrada(null, quien.nombre()));
        return propuestas.save(new PropuestaIa(entrada.getId(), tipo.clave(), casado.titulo(),
                json(casado.datos()), json(casado.avisos()))).getId();
    }

    /** Si esa propuesta la creó ese usuario desde una sesión de Claude: las únicas que Claude puede aceptar o descartar. */
    @Transactional(readOnly = true)
    public boolean esDeClaudeDe(Long propuestaId, QuienAcepta quien) {
        return propuestas.findById(propuestaId)
                .flatMap(propuesta -> entradas.findById(propuesta.getEntradaId()))
                .filter(entrada -> entrada.getCanal() == CanalEntrada.CLAUDE && quien != null
                        && quien.usuarioId() != null && quien.usuarioId().equals(entrada.getSolicitanteId()))
                .isPresent();
    }

    /**
     * Los ficheros (la ficha técnica, las fotos) que una sesión de Claude sube
     * a una propuesta suya después de proponerla: el MCP no lleva ficheros, y
     * la sesión los manda aparte por la dirección de subida
     * ({@code SubidaMcp}). Quedan como documentos de su entrada y de la
     * propuesta, igual que los de un correo: se ven en el detalle, sus
     * imágenes salen entre las candidatas a foto y, al aceptar, el tipo hace
     * con ellos lo de siempre. Solo a una propuesta <b>pendiente</b> hecha desde
     * Claude por ese mismo usuario, y con los topes de una entrada.
     *
     * @return los nombres con que se han guardado
     * @throws IllegalArgumentException si no es suya, ya está resuelta, no trae
     *                                  nada o pasa de los topes
     */
    @Transactional
    public List<String> adjuntar(Long propuestaId, Long usuarioId, List<Adjunto> ficheros) {
        PropuestaIa propuesta = propuestas.findById(propuestaId)
                .orElseThrow(() -> new IllegalArgumentException("No hay ninguna propuesta " + propuestaId + "."));
        EntradaPropuesta entrada = entradas.findById(propuesta.getEntradaId()).orElseThrow();
        if (entrada.getCanal() != CanalEntrada.CLAUDE || usuarioId == null
                || !usuarioId.equals(entrada.getSolicitanteId())) {
            throw new IllegalArgumentException("Solo se pueden subir ficheros a una propuesta hecha desde Claude "
                    + "por el mismo usuario.");
        }
        return guardarAdjuntos(propuesta, entrada, ficheros,
                "No ha llegado ningún fichero (¿la ruta del -F estaba bien?).");
    }

    /**
     * Los ficheros (la ficha técnica, las fotos) que alguien añade a mano a una
     * propuesta desde su detalle en el menú: sin usuario, como el resto de esa
     * pantalla, y a una de cualquier canal. Quedan como los que sube Claude:
     * documentos de la entrada y de la propuesta.
     *
     * @return los nombres con que se han guardado
     * @throws IllegalArgumentException si no existe, ya está resuelta, no trae
     *                                  nada o pasa de los topes
     */
    @Transactional
    public List<String> adjuntarDesdeElMenu(Long propuestaId, List<Adjunto> ficheros) {
        PropuestaIa propuesta = propuestas.findById(propuestaId)
                .orElseThrow(() -> new IllegalArgumentException("No hay ninguna propuesta " + propuestaId + "."));
        EntradaPropuesta entrada = entradas.findById(propuesta.getEntradaId()).orElseThrow();
        return guardarAdjuntos(propuesta, entrada, ficheros, "Elige o suelta al menos un fichero.");
    }

    private List<String> guardarAdjuntos(PropuestaIa propuesta, EntradaPropuesta entrada, List<Adjunto> ficheros,
                                         String sinFicheros) {
        if (!propuesta.pendiente()) {
            throw new IllegalArgumentException("Esa propuesta ya está resuelta: ya no se le pueden subir ficheros.");
        }
        List<Adjunto> conContenido = ficheros == null ? List.of() : ficheros.stream()
                .filter(fichero -> fichero != null && fichero.bytes() != null && fichero.bytes().length > 0)
                .toList();
        if (conContenido.isEmpty()) {
            throw new IllegalArgumentException(sinFicheros);
        }
        int yaTiene = documentos.resumenes(List.of(entrada.getId())).size();
        if (yaTiene + conContenido.size() > MAX_ADJUNTOS) {
            throw new IllegalArgumentException("Una propuesta admite hasta " + MAX_ADJUNTOS + " ficheros; ya tiene "
                    + yaTiene + " y llegan " + conContenido.size() + ".");
        }
        List<String> guardados = new ArrayList<>();
        for (Adjunto fichero : conContenido) {
            String nombre = recortado(soloNombre(fichero.nombre()), LARGO_NOMBRE);
            if (fichero.bytes().length > MAX_BYTES_ADJUNTO) {
                throw new IllegalArgumentException("«" + nombre + "» pesa más de "
                        + MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB.");
            }
            DocumentoEntrada documento = documentos.save(new DocumentoEntrada(entrada.getId(), nombre,
                    recortado(mimeDe(nombre, fichero.mime()), LARGO_MIME), fichero.bytes()));
            enlaces.save(new PropuestaDocumento(propuesta.getId(), documento.getId()));
            guardados.add(nombre);
        }
        return guardados;
    }

    /**
     * El tipo de un fichero subido con {@code curl}: el que diga, salvo que no
     * diga nada útil ({@code application/octet-stream}), y entonces el de su
     * extensión. Sin esto un PDF no se enseñaría en línea ni una foto saldría
     * entre las candidatas.
     */
    static String mimeDe(String nombre, String declarado) {
        if (declarado != null && !declarado.isBlank() && !declarado.startsWith("application/octet-stream")) {
            return declarado;
        }
        String minusculas = nombre == null ? "" : nombre.toLowerCase(java.util.Locale.ROOT);
        int punto = minusculas.lastIndexOf('.');
        return switch (punto < 0 ? "" : minusculas.substring(punto + 1)) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "heic" -> "image/heic";
            case "heif" -> "image/heif";
            case "tif", "tiff" -> "image/tiff";
            case "bmp" -> "image/bmp";
            default -> declarado == null || declarado.isBlank() ? "application/octet-stream" : declarado;
        };
    }

    /** Las entradas que se están leyendo o esperan su turno: mientras haya alguna, la pantalla se refresca sola. */
    public List<Long> leyendo() {
        return entradas.idsEnEstado(List.of(EstadoEntrada.PENDIENTE, EstadoEntrada.LEYENDO));
    }

    /** Una propuesta con todo lo que enseña su pantalla. */
    @Transactional(readOnly = true)
    public Optional<Detalle> detalle(Long propuestaId) {
        PropuestaIa propuesta = propuestaId == null ? null : propuestas.findById(propuestaId).orElse(null);
        if (propuesta == null) {
            return Optional.empty();
        }
        EntradaPropuesta entrada = entradas.findById(propuesta.getEntradaId()).orElseThrow();
        TipoPropuesta tipo = tipos.porClave(propuesta.getTipo()).orElse(null);
        ObjectNode datos = objeto(propuesta.getDatos());
        if (tipo != null && propuesta.pendiente()) {
            datos = tipo.refrescar(datos);
        }
        Set<Long> suyos = enlaces.findByPropuestaIdOrderByDocumentoId(propuesta.getId()).stream()
                .map(PropuestaDocumento::getDocumentoId).collect(Collectors.toCollection(LinkedHashSet::new));
        String enlace = tipo != null && propuesta.getResultado() != null ? tipo.enlace(propuesta.getResultado())
                : null;
        return Optional.of(new Detalle(propuesta, entrada, tipo, datos, avisos(propuesta.getAvisos()),
                documentos.resumenes(List.of(entrada.getId())), suyos,
                llamadas.findByEntradaIdAndPruebaFalseOrderById(entrada.getId()), frases(entrada.getAvisos()),
                enlace));
    }

    /** Un documento de una entrada, con sus bytes. */
    public Optional<DocumentoEntrada> documento(Long id) {
        return id == null ? Optional.empty() : documentos.findById(id);
    }

    /** Los documentos de una propuesta, con sus bytes. */
    public List<DocumentoEntrada> documentosDe(Long propuestaId) {
        List<Long> ids = enlaces.findByPropuestaIdOrderByDocumentoId(propuestaId).stream()
                .map(PropuestaDocumento::getDocumentoId).toList();
        return documentos.findAllById(ids).stream()
                .sorted((uno, otro) -> uno.getId().compareTo(otro.getId())).toList();
    }

    // --- Resolver ---

    /**
     * Acepta una propuesta: es lo único de todo el centro de propuestas que
     * escribe en el sistema, y lo hace el tipo. Todo o nada: si el tipo
     * rechaza un dato, no se guarda nada y la propuesta sigue pendiente.
     *
     * De dos «Aceptar» seguidos solo escribe el primero: la propuesta se
     * reclama con una sentencia condicional antes de escribir.
     *
     * @param datos los del formulario, ya corregidos por la persona
     * @param fotos las imágenes marcadas, ya en JPEG
     * @return la dirección de lo que se ha creado
     * @throws IllegalArgumentException si un dato no vale o la propuesta no tiene tipo
     * @throws IllegalStateException    si ya no está pendiente o lo que hay ya no permite aceptarla
     */
    @Transactional
    public String aceptar(Long id, ObjectNode datos, List<FotoElegida> fotos) {
        return aceptar(id, datos, fotos, ContextoAceptar.SIN_USUARIO);
    }

    /**
     * Acepta sabiendo quién lo hace (la sesión de {@code /app} o el token de
     * Claude) y con lo que añade en ese momento. Un tipo que
     * no {@link TipoPropuesta#aceptaSinUsuario} no se acepta sin saber quién.
     */
    @Transactional
    public String aceptar(Long id, ObjectNode datos, List<FotoElegida> fotos, ContextoAceptar contexto) {
        if (propuestas.reclamar(id, LocalDateTime.now()) == 0) {
            throw new IllegalStateException(propuestas.findById(id)
                    .map(propuesta -> "Esa propuesta ya está "
                            + (propuesta.getEstado() == EstadoPropuesta.ACEPTADA ? "aceptada." : "descartada."))
                    .orElse("Esa propuesta ya no existe."));
        }
        PropuestaIa propuesta = propuestas.findById(id).orElseThrow();
        if (propuesta.getTipo() == null) {
            throw new IllegalArgumentException("Elige primero de qué tipo es esta propuesta.");
        }
        TipoPropuesta tipo = tipos.porClave(propuesta.getTipo()).orElseThrow(() -> new IllegalStateException(
                "El tipo " + propuesta.getTipo() + " ya no existe en el programa."));
        ContextoAceptar con = contexto == null ? ContextoAceptar.SIN_USUARIO : contexto;
        if (!tipo.aceptaSinUsuario() && con.quien() == null) {
            throw new IllegalArgumentException("«" + tipo.nombre() + "» se acepta en la app de modelos, con tu "
                    + "usuario: queda apuntado quién lo hizo.");
        }
        ObjectNode losDatos = datos == null ? objeto(propuesta.getDatos()) : datos;
        String resultado = tipo.aceptar(losDatos, documentosDe(id), fotos == null ? List.of() : fotos, con);
        propuesta.aceptar(resultado, json(losDatos), con.quien() == null ? null : con.quien().usuarioId());
        return tipo.enlace(resultado);
    }

    /** Descarta una propuesta pendiente. No escribe nada en el sistema y no borra nada: queda en el historial. */
    @Transactional
    public void descartar(Long id, String motivo) {
        descartar(id, motivo, null);
    }

    /** Descarta apuntando quién lo hace, cuando se sabe. */
    @Transactional
    public void descartar(Long id, String motivo, QuienAcepta quien) {
        PropuestaIa propuesta = pendiente(id);
        propuesta.descartar(blanco(motivo) ? null : recortado(motivo, LARGO_MOTIVO),
                quien == null ? null : quien.usuarioId());
    }

    /** Borra del historial una propuesta descartada; su entrada y sus documentos se quedan. */
    @Transactional
    public void borrar(Long id) {
        PropuestaIa propuesta = propuestas.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Esa propuesta ya no existe."));
        if (propuesta.getEstado() != EstadoPropuesta.DESCARTADA) {
            throw new IllegalStateException("Solo se borra una propuesta descartada.");
        }
        propuestas.delete(propuesta);
    }

    /** Guarda lo que la persona lleva corregido en el formulario, sin aceptar. */
    @Transactional
    public void guardarDatos(Long id, ObjectNode datos) {
        pendiente(id).corregir(json(datos));
    }

    /**
     * Cambia el tipo de una propuesta pendiente (y es como se resuelve una sin
     * clasificar). Con IA, la entrada entera se vuelve a leer con ese tipo: se
     * borran sus propuestas pendientes y las nuevas llegan por el hilo de
     * siempre. Sin IA, la propuesta pasa a ese tipo con el formulario en blanco.
     *
     * @return true si la entrada se está volviendo a leer (la propuesta ya no existe)
     * @throws IllegalArgumentException si ese tipo no existe
     */
    @Transactional
    public boolean cambiarTipo(Long id, String claveTipo) {
        PropuestaIa propuesta = pendiente(id);
        TipoPropuesta tipo = tipos.porClave(claveTipo)
                .orElseThrow(() -> new IllegalArgumentException("No hay ningún tipo de propuesta " + claveTipo + "."));
        if (entradas.findById(propuesta.getEntradaId()).map(EntradaPropuesta::getCanal).orElse(null)
                == CanalEntrada.CLAUDE) {
            // Cambiar el tipo es volver a leer la entrada, y esta no tiene nada que leer: llegó ya leída. Releerla
            // (o darle el formulario en blanco) sería perder lo que se propuso.
            throw new IllegalStateException("Esta propuesta la mandó Claude ya leída y no se puede volver a leer con "
                    + "otro tipo: descártala y que la proponga otra vez.");
        }
        if (!lector.disponible()) {
            propuesta.cambiarTipo(tipo.clave(), tipo.nombre() + " · " + propuesta.getTitulo(),
                    json(tipo.datosVacios()), "[]");
            return false;
        }
        EntradaPropuesta entrada = entradas.findById(propuesta.getEntradaId()).orElseThrow();
        propuestas.deleteAll(propuestas.findByEntradaIdAndEstado(entrada.getId(), EstadoPropuesta.PENDIENTE));
        entrada.fijarTipo(tipo.clave());
        entrada.reiniciar();
        eventos.publishEvent(new EntradaRecibida(entrada.getId()));
        return true;
    }

    /**
     * Vuelve a intentar leer una entrada que quedó en error. Sus propuestas pendientes (la de respaldo que se le
     * dejó para rellenar a mano) se quitan: si ahora se lee, lo leído las sustituye; si vuelve a fallar, se le deja
     * otra.
     */
    @Transactional
    public void reintentar(Long entradaId) {
        EntradaPropuesta entrada = entradas.findById(entradaId)
                .orElseThrow(() -> new IllegalArgumentException("Esa entrada ya no existe."));
        if (entrada.getEstado() != EstadoEntrada.ERROR) {
            throw new IllegalStateException("Esa entrada no está en error.");
        }
        propuestas.deleteAll(propuestas.findByEntradaIdAndEstado(entrada.getId(), EstadoPropuesta.PENDIENTE));
        entrada.reiniciar();
        eventos.publishEvent(new EntradaRecibida(entrada.getId()));
    }

    // --- Ayudas ---

    private PropuestaIa pendiente(Long id) {
        PropuestaIa propuesta = propuestas.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Esa propuesta ya no existe."));
        if (!propuesta.pendiente()) {
            throw new IllegalStateException("Esa propuesta ya está "
                    + (propuesta.getEstado() == EstadoPropuesta.ACEPTADA ? "aceptada." : "descartada."));
        }
        return propuesta;
    }

    private PropuestaVista vista(PropuestaIa propuesta) {
        Optional<TipoPropuesta> tipo = tipos.porClave(propuesta.getTipo());
        return new PropuestaVista(propuesta, tipo.map(TipoPropuesta::nombre).orElse("Sin clasificar"),
                avisos(propuesta.getAvisos()).stream().filter(AvisoPropuesta::revisar).count(),
                tipo.isPresent() && propuesta.getResultado() != null ? tipo.get().enlace(propuesta.getResultado())
                        : null);
    }

    private List<AvisoPropuesta> avisos(String json) {
        if (blanco(json)) {
            return List.of();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<AvisoPropuesta>>() { });
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private List<String> frases(String json) {
        if (blanco(json)) {
            return List.of();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<String>>() { });
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private ObjectNode objeto(String json) {
        try {
            JsonNode nodo = blanco(json) ? null : mapper.readTree(json);
            return nodo instanceof ObjectNode objeto ? objeto : mapper.createObjectNode();
        } catch (JsonProcessingException e) {
            return mapper.createObjectNode();
        }
    }

    private String json(Object valor) {
        try {
            return mapper.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se ha podido escribir el JSON de una propuesta", e);
        }
    }

    /**
     * El nombre de un fichero subido, sin la ruta que algunos navegadores le
     * ponen delante. A mano y no con {@code Paths.get}: un carácter que el
     * sistema no admite en una ruta lanzaría antes de guardar nada.
     */
    public static String soloNombre(String nombreSubido) {
        if (nombreSubido == null) {
            return "fichero";
        }
        String nombre = nombreSubido.substring(
                Math.max(nombreSubido.lastIndexOf('/'), nombreSubido.lastIndexOf('\\')) + 1).trim();
        return nombre.isEmpty() ? "fichero" : nombre;
    }

    private static String recortado(String texto, int largo) {
        if (blanco(texto)) {
            return null;
        }
        String limpio = texto.strip();
        return limpio.length() <= largo ? limpio : limpio.substring(0, largo);
    }

    private static boolean blanco(String texto) {
        return texto == null || texto.isBlank();
    }
}
