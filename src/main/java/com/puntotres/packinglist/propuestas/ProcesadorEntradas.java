package com.puntotres.packinglist.propuestas;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import jakarta.annotation.PreDestroy;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.Clasificacion;
import com.puntotres.packinglist.propuestas.ia.DocumentoParaIa;
import com.puntotres.packinglist.propuestas.ia.Extraccion;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.ia.LecturaFallida;
import com.puntotres.packinglist.propuestas.ia.Material;
import com.puntotres.packinglist.propuestas.ia.Reparto;
import com.puntotres.packinglist.propuestas.ia.Uso;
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
import com.puntotres.packinglist.propuestas.persistence.ResumenDocumento;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.Directo;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Lee las entradas del centro de propuestas en segundo plano: guardar una
 * entrada nunca espera a la IA, y que la IA falle nunca pierde lo que llegó.
 * Es el patrón de la transcripción de las notas de voz.
 *
 * Cada entrada pasa por un solo hilo ({@code propuestas}), una detrás de otra,
 * y cada paso va en su propia transacción: no se tiene una abierta mientras se
 * espera a la red ni mientras se abre un PDF.
 * <ol>
 * <li>Llega por {@link EntradaRecibida}, cuando se confirma la transacción que
 * la guardó. Al arrancar se vuelven a encolar las que se quedaron a medias.</li>
 * <li><b>Preparar</b>: se mandan al modelo los PDF (hasta {@value #MAX_PAGINAS_PDF}
 * páginas) y las imágenes (de {@value #LADO_MINIMO_IMAGEN} px o más, reducidas);
 * cualquier otro adjunto se queda guardado, sin leer y con su aviso.</li>
 * <li><b>Tipo</b>: el fijado por palabra clave o desplegable, o lo que diga el
 * clasificador.</li>
 * <li><b>Extraer</b> con el esquema de cada tipo, y <b>casar</b> en Java cada
 * elemento con lo que ya existe.</li>
 * <li>Una propuesta pendiente por elemento. Si no sale ninguna, una sin
 * clasificar: una entrada nunca desaparece.</li>
 * </ol>
 *
 * Un fallo de la IA o de la red se reintenta en vueltas sucesivas hasta
 * {@value #MAX_INTENTOS} veces; después la entrada queda en {@code ERROR} con
 * su motivo, a la vista. Un modelo que ya no existe es error al momento: no se
 * sustituye por otro en silencio.
 */
@Service
public class ProcesadorEntradas {

    private static final Logger LOG = LoggerFactory.getLogger(ProcesadorEntradas.class);

    /** Las veces que se intenta leer una entrada antes de darla por fallida. */
    public static final int MAX_INTENTOS = 3;

    /** Un PDF con más páginas no se manda al modelo: se guarda y se avisa. */
    public static final int MAX_PAGINAS_PDF = 100;

    /** Una imagen con un lado menor se ignora: es el logo de una firma. El mismo umbral que {@code ImagenesDePdf}. */
    public static final int LADO_MINIMO_IMAGEN = 300;

    /** Lo que se manda como mucho en una petición: la API admite 32 MB y el base64 engorda un tercio. */
    static final long MAX_BYTES_PETICION = 22L * 1024 * 1024;

    /** El aviso de una entrada que se ha guardado sin leer porque no hay IA. */
    public static final String SIN_IA = "Sin leer: la lectura con IA no está configurada. "
            + "Elige el tipo y rellena la propuesta a mano.";

    private static final int LARGO_ERROR = 2000;

    private final EntradaPropuestaRepository entradas;
    private final DocumentoEntradaRepository documentos;
    private final PropuestaIaRepository propuestas;
    private final PropuestaDocumentoRepository enlaces;
    private final LlamadaIaRepository llamadas;
    private final TiposPropuesta tipos;
    private final LectorIa lector;
    private final AjustesIa ajustes;
    private final ObjectMapper mapper;
    private final ImagenesEntrada imagenes;
    private final ApplicationEventPublisher eventos;
    private final TransactionTemplate transaccion;
    private final ExecutorService hilo = Executors.newSingleThreadExecutor(tarea -> {
        Thread nuevo = new Thread(tarea, "propuestas");
        nuevo.setDaemon(true);
        return nuevo;
    });

    /** Las encoladas que no han acabado todavía, la que está en marcha incluida. */
    private final AtomicInteger pendientes = new AtomicInteger();

    /** Las que ya están en la cola o en marcha: una entrada no se encola dos veces. */
    private final Set<Long> enCola = ConcurrentHashMap.newKeySet();

    public ProcesadorEntradas(EntradaPropuestaRepository entradas, DocumentoEntradaRepository documentos,
                              PropuestaIaRepository propuestas, PropuestaDocumentoRepository enlaces,
                              LlamadaIaRepository llamadas, TiposPropuesta tipos, LectorIa lector,
                              AjustesIa ajustes, ObjectMapper mapper, ImagenesEntrada imagenes,
                              ApplicationEventPublisher eventos, PlatformTransactionManager transacciones) {
        this.imagenes = imagenes;
        this.entradas = entradas;
        this.documentos = documentos;
        this.propuestas = propuestas;
        this.enlaces = enlaces;
        this.llamadas = llamadas;
        this.tipos = tipos;
        this.lector = lector;
        this.ajustes = ajustes;
        this.mapper = mapper;
        this.eventos = eventos;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** Una entrada recién guardada; se encola cuando su transacción ya se ha confirmado. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void alRecibir(EntradaRecibida evento) {
        encolar(evento.entradaId());
    }

    /** Las que se quedaron a medias con la aplicación parada; si no, se verían «Leyendo…» para siempre. */
    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        try {
            entradas.idsEnEstado(List.of(EstadoEntrada.PENDIENTE, EstadoEntrada.LEYENDO)).forEach(this::encolar);
        } catch (RuntimeException e) {
            LOG.warn("No se han podido encolar las entradas pendientes al arrancar", e);
        }
    }

    /**
     * La vuelta siguiente de las que esperan: las que fallaron y aún tienen
     * intentos, y cualquiera que se haya quedado pendiente sin que nadie la
     * encolara (un «Reintentar» pulsado justo mientras terminaba). Una que ya
     * está en la cola no se repite. No lanza nunca: una excepción aquí pararía
     * las vueltas siguientes.
     */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void reintentarPendientes() {
        try {
            entradas.idsEnEstado(List.of(EstadoEntrada.PENDIENTE)).forEach(this::encolar);
        } catch (RuntimeException e) {
            LOG.warn("No se han podido reencolar las entradas que fallaron", e);
        }
    }

    /** La pone en la cola del hilo de las propuestas; vuelve enseguida. Una que ya está en cola no se repite. */
    public void encolar(Long entradaId) {
        if (entradaId == null || !enCola.add(entradaId)) {
            return;
        }
        pendientes.incrementAndGet();
        try {
            hilo.execute(() -> {
                boolean terminada = false;
                try {
                    terminada = procesar(entradaId);
                } catch (Throwable fallo) {
                    LOG.warn("Ha fallado la lectura de la entrada {}", entradaId, fallo);
                    terminada = dejarFallida(entradaId, fallo);
                } finally {
                    // Fuera de la cola ANTES de avisar a quien escucha: avisar puede tardar (el
                    // canal de correo contesta por la red) y, mientras, un «Reintentar» tiene
                    // que poder encolarla otra vez.
                    enCola.remove(entradaId);
                    if (terminada) {
                        avisarDeQueHaTerminado(entradaId);
                    }
                    pendientes.decrementAndGet();
                }
            });
        } catch (RejectedExecutionException parado) {
            enCola.remove(entradaId);
            pendientes.decrementAndGet();
            LOG.warn("No se lee la entrada {}: la aplicación se está parando", entradaId);
        }
    }

    /** Corre una tarea cualquiera en el hilo de las propuestas (la prueba de modelos): una sola llamada a la IA a la vez. */
    public void enElHilo(Runnable tarea) {
        pendientes.incrementAndGet();
        try {
            hilo.execute(() -> {
                try {
                    tarea.run();
                } catch (Throwable fallo) {
                    LOG.warn("Ha fallado una tarea del hilo de las propuestas", fallo);
                } finally {
                    pendientes.decrementAndGet();
                }
            });
        } catch (RejectedExecutionException parado) {
            pendientes.decrementAndGet();
        }
    }

    /** Cuántas quedan por acabar (para los tests: se espera a que sea 0). */
    public int pendientes() {
        return pendientes.get();
    }

    @PreDestroy
    void parar() {
        hilo.shutdownNow();
    }

    // --- Una entrada ---

    /** Lo de una entrada que hace falta fuera de la transacción. */
    private record Trabajo(Long id, String asunto, String texto, String instruccion, String tipoPedido,
                           String solicitante, int intentos, List<DocumentoEntrada> documentos, boolean directa) {
    }

    /** Una propuesta por guardar. */
    private record Borrador(String tipo, String titulo, String datos, String avisos, List<Long> documentos) {
    }

    private record Resultado(List<Borrador> borradores, List<String> avisos) {
    }

    /** @return si la entrada ha terminado (leída o en error definitivo); false si no había nada que hacer o queda otro intento */
    private boolean procesar(Long id) {
        Trabajo trabajo = transaccion.execute(estado -> empezar(id));
        if (trabajo == null) {
            return false;
        }
        String porQueNoDirecta = null;
        if (trabajo.directa()) {
            porQueNoDirecta = intentarDirecta(id);
            if (porQueNoDirecta == null) {
                return true;
            }
        }
        List<LlamadaIa> hechas = new ArrayList<>();
        try {
            Resultado leido = leer(trabajo, hechas);
            if (porQueNoDirecta != null) {
                leido.avisos().add(0, "No se ha enviado directamente: " + porQueNoDirecta
                        + ". Queda aquí como propuesta, para revisarla y aceptarla.");
            }
            Resultado resultado = leido;
            transaccion.executeWithoutResult(estado -> guardar(id, resultado, hechas));
        } catch (LecturaFallida fallo) {
            boolean definitivo = !fallo.reintentable() || trabajo.intentos() >= MAX_INTENTOS;
            LOG.warn("No se ha podido leer la entrada {} (intento {}): {}", id, trabajo.intentos(),
                    fallo.getMessage());
            transaccion.executeWithoutResult(estado -> apuntarFallo(id, mensajeDe(fallo), definitivo, hechas));
            return definitivo;
        }
        return true;
    }

    /**
     * El envío directo: sin IA y sin bandeja. Lo decide y lo hace el tipo
     * ({@link TipoPropuesta#directo}); aquí solo se guarda lo que queda en el
     * historial —una propuesta ya aceptada, a nombre de quien la mandó— o se
     * devuelve por qué no ha podido ser, y entonces la entrada sigue el camino
     * de todas. Se intenta <b>una sola vez</b> ({@link #empezar} ya le ha
     * quitado la marca): un reintento posterior no la manda cuando a la
     * persona ya se le ha dicho que quedaba como propuesta.
     *
     * @return null si se ha enviado; si no, el motivo
     */
    private String intentarDirecta(Long id) {
        try {
            return transaccion.execute(estado -> enviarDirecta(id));
        } catch (IllegalArgumentException | IllegalStateException | java.util.NoSuchElementException rechazo) {
            // El tipo, o el servicio al que llama, no lo admite: la transacción ya está deshecha.
            return mensajeLimpio(rechazo.getMessage());
        } catch (RuntimeException inesperado) {
            LOG.error("Ha fallado el envío directo de la entrada {}", id, inesperado);
            return "ha fallado el envío (error inesperado)";
        }
    }

    private String enviarDirecta(Long id) {
        EntradaPropuesta entrada = entradas.findById(id).orElse(null);
        TipoPropuesta tipo = entrada == null ? null : tipos.porClave(entrada.getTipoPedido()).orElse(null);
        if (tipo == null || entrada.getSolicitanteId() == null) {
            return "no se sabe quién la manda o de qué tipo es";
        }
        List<DocumentoEntrada> suyos = documentos.findByEntradaIdOrderById(id);
        Directo directo = tipo.directo(new ContextoEntrada(entrada.getInstruccion(), entrada.getSolicitanteNombre()),
                suyos, new QuienAcepta(entrada.getSolicitanteId(), entrada.getSolicitanteNombre()));
        if (!directo.enviado()) {
            return mensajeLimpio(directo.motivo());
        }
        String datos = json(directo.datos());
        PropuestaIa propuesta = propuestas.save(new PropuestaIa(id, tipo.clave(), directo.titulo(), datos, "[]"));
        propuesta.aceptar(directo.resultado(), datos, entrada.getSolicitanteId());
        suyos.forEach(documento -> enlaces.save(new PropuestaDocumento(propuesta.getId(), documento.getId())));
        entrada.leidaSinIa(null);
        return null;
    }

    /** Un motivo que va en mitad de una frase: sin el punto final y con algo que decir aunque venga vacío. */
    private static String mensajeLimpio(String mensaje) {
        String texto = mensaje == null || mensaje.isBlank() ? "no ha sido posible" : mensaje.strip();
        return texto.endsWith(".") ? texto.substring(0, texto.length() - 1) : texto;
    }

    /** Dice a quien escuche (el canal de correo) que la entrada ha terminado. Un fallo de quien escucha no para el hilo. */
    private void avisarDeQueHaTerminado(Long id) {
        try {
            eventos.publishEvent(new EntradaProcesada(id));
        } catch (RuntimeException e) {
            LOG.warn("Ha fallado quien escuchaba el final de la entrada {}", id, e);
        }
    }

    /** Empieza un intento; null si ya no hay nada que hacer con la entrada (borrada, ya leída, en error). */
    private Trabajo empezar(Long id) {
        EntradaPropuesta entrada = entradas.findById(id).orElse(null);
        if (entrada == null || (entrada.getEstado() != EstadoEntrada.PENDIENTE
                && entrada.getEstado() != EstadoEntrada.LEYENDO)) {
            return null;
        }
        entrada.empezarLectura();
        // El envío directo se intenta UNA vez, acabe como acabe: la marca se quita aquí, al empezar, y no al
        // terminar. Si el intento muere a medias (el programa se cae, se acaba la memoria), la entrada queda en
        // error como cualquier otra y un «Reintentar» posterior la lee como propuesta, no la manda por su cuenta.
        boolean directa = entrada.isDirecta();
        entrada.yaNoEsDirecta();
        return new Trabajo(id, entrada.getAsunto(), entrada.getTexto(), entrada.getInstruccion(),
                entrada.getTipoPedido(), entrada.getSolicitanteNombre(), entrada.getIntentos(),
                documentos.findByEntradaIdOrderById(id), directa);
    }

    private Resultado leer(Trabajo trabajo, List<LlamadaIa> hechas) {
        List<String> avisos = new ArrayList<>();
        List<DocumentoParaIa> legibles = preparar(trabajo.documentos(), avisos);
        List<Long> todos = trabajo.documentos().stream().map(DocumentoEntrada::getId).toList();
        Optional<TipoPropuesta> fijado = tipos.porClave(trabajo.tipoPedido());
        List<Borrador> borradores = new ArrayList<>();

        if (!lector.disponible()) {
            avisos.add(0, SIN_IA);
            borradores.add(fijado.map(tipo -> vacio(tipo, trabajo, todos)).orElseGet(() -> sinClasificar(trabajo, todos)));
            return new Resultado(borradores, avisos);
        }

        boolean hayMaterial = !legibles.isEmpty() || !blanco(trabajo.texto());
        List<Reparto> repartos = List.of();
        if (!hayMaterial) {
            avisos.add("No hay nada que la IA pueda leer en esta entrada.");
        } else if (fijado.isPresent()) {
            repartos = List.of(new Reparto(fijado.get().clave(), List.of()));
        } else {
            String modelo = ajustes.modeloPara(AjustesIa.CLASIFICAR);
            Clasificacion clasificacion = lector.clasificar(modelo,
                    new Material(trabajo.texto(), trabajo.instruccion(), legibles), tipos.todos());
            hechas.add(llamada(trabajo.id(), PasoIa.CLASIFICAR, null, modelo, clasificacion.uso()));
            repartos = clasificacion.repartos() == null ? List.of() : clasificacion.repartos().stream()
                    .filter(reparto -> reparto != null && tipos.porClave(reparto.tipo()).isPresent())
                    .toList();
        }

        ContextoEntrada contexto = new ContextoEntrada(trabajo.instruccion(), trabajo.solicitante());
        int fuera = 0;
        for (Reparto reparto : repartos) {
            TipoPropuesta tipo = tipos.porClave(reparto.tipo()).orElseThrow();
            List<DocumentoParaIa> suyos = delReparto(reparto, legibles);
            String modelo = ajustes.modeloPara(tipo.clave());
            Extraccion extraccion = lector.extraer(modelo,
                    new Material(trabajo.texto(), trabajo.instruccion(), suyos), tipo);
            hechas.add(llamada(trabajo.id(), PasoIa.EXTRAER, tipo.clave(), modelo, extraccion.uso()));
            JsonNode elementos = extraccion.json() == null ? null : extraccion.json().path("elementos");
            if (elementos == null || !elementos.isArray()) {
                continue;
            }
            for (JsonNode elemento : elementos) {
                if (borradores.size() >= Propuestas.MAX_PROPUESTAS) {
                    fuera++;
                    continue;
                }
                Casado casado = tipo.casar(elemento, contexto);
                borradores.add(new Borrador(tipo.clave(), casado.titulo(), json(casado.datos()),
                        json(casado.avisos()), documentosDe(elemento, suyos, trabajo.documentos(), todos)));
            }
        }
        if (fuera > 0) {
            avisos.add("Los documentos traen " + (Propuestas.MAX_PROPUESTAS + fuera) + " cosas que dar de alta: se han "
                    + "creado las " + Propuestas.MAX_PROPUESTAS + " primeras y " + fuera
                    + (fuera == 1 ? " se ha quedado fuera." : " se han quedado fuera."));
        }
        if (borradores.isEmpty()) {
            if (fijado.isPresent() && hayMaterial) {
                avisos.add("La IA no ha encontrado ningún dato de «" + fijado.get().nombre()
                        + "»: el formulario está vacío.");
            }
            borradores.add(fijado.map(tipo -> vacio(tipo, trabajo, todos)).orElseGet(() -> sinClasificar(trabajo, todos)));
        }
        return new Resultado(borradores, avisos);
    }

    /**
     * Lo que se le puede mandar al modelo. El número de cada documento es su
     * puesto (desde 1) entre los de la entrada, se mande o no: así un número
     * vale lo mismo en todas las llamadas.
     */
    List<DocumentoParaIa> preparar(List<DocumentoEntrada> documentosDeLaEntrada, List<String> avisos) {
        List<DocumentoParaIa> legibles = new ArrayList<>();
        long bytes = 0;
        for (int i = 0; i < documentosDeLaEntrada.size(); i++) {
            DocumentoEntrada documento = documentosDeLaEntrada.get(i);
            String nombre = documento.getNombre();
            DocumentoParaIa paraIa;
            if (esPdf(documento)) {
                paraIa = pdf(i + 1, documento, avisos);
            } else if (esImagen(documento)) {
                paraIa = imagen(i + 1, documento, avisos);
            } else {
                avisos.add("«" + nombre + "» se ha guardado pero no se ha leído: solo se leen PDF e imágenes.");
                continue;
            }
            if (paraIa == null) {
                continue;
            }
            if (bytes + paraIa.bytes().length > MAX_BYTES_PETICION) {
                avisos.add("«" + nombre + "» se ha guardado pero no se ha leído: con él, lo que se manda a la IA "
                        + "pasa de " + MAX_BYTES_PETICION / (1024 * 1024) + " MB.");
                continue;
            }
            bytes += paraIa.bytes().length;
            legibles.add(paraIa);
        }
        return legibles;
    }

    private DocumentoParaIa pdf(int indice, DocumentoEntrada documento, List<String> avisos) {
        int paginas;
        boolean protegido;
        try (PDDocument abierto = Loader.loadPDF(documento.getContenido())) {
            paginas = abierto.getNumberOfPages();
            protegido = abierto.isEncrypted();
        } catch (IOException | RuntimeException ilegible) {
            avisos.add("«" + documento.getNombre() + "» se ha guardado pero no se ha leído: no es un PDF que se pueda "
                    + "abrir (¿tiene contraseña?).");
            return null;
        }
        if (protegido) {
            // Un PDF con restricción de copia o impresión se abre sin contraseña, pero va cifrado, y la
            // API no admite PDF cifrados: mandarlo tumbaría la entrada entera, con sus otros documentos.
            avisos.add("«" + documento.getNombre() + "» se ha guardado pero no se ha leído: está protegido "
                    + "(cifrado) y la IA no admite PDF protegidos.");
            return null;
        }
        if (paginas > MAX_PAGINAS_PDF) {
            avisos.add("«" + documento.getNombre() + "» se ha guardado pero no se ha leído: tiene " + paginas
                    + " páginas y solo se leen PDF de hasta " + MAX_PAGINAS_PDF + ".");
            return null;
        }
        return new DocumentoParaIa(indice, documento.getNombre(), "application/pdf", documento.getContenido());
    }

    /** Una imagen, ya como JPEG reducido y enderezado (también las HEIC del móvil); null si no se manda. */
    private DocumentoParaIa imagen(int indice, DocumentoEntrada documento, List<String> avisos) {
        byte[] jpeg = imagenes.jpegReducido(documento.getNombre(), documento.getContenido()).orElse(null);
        BufferedImage leida = null;
        if (jpeg != null) {
            try {
                leida = ImageIO.read(new ByteArrayInputStream(jpeg));
            } catch (IOException | RuntimeException ilegible) {
                // Igual que si no fuera una imagen: el aviso de abajo.
            }
        }
        if (leida == null) {
            avisos.add("«" + documento.getNombre() + "» se ha guardado pero no se ha leído: no es una imagen que se "
                    + "pueda abrir.");
            return null;
        }
        if (Math.min(leida.getWidth(), leida.getHeight()) < LADO_MINIMO_IMAGEN) {
            return null;
        }
        return new DocumentoParaIa(indice, documento.getNombre(), "image/jpeg", jpeg);
    }

    public static boolean esPdf(DocumentoEntrada documento) {
        byte[] bytes = documento.getContenido();
        boolean cabecera = bytes != null && bytes.length > 4 && bytes[0] == '%' && bytes[1] == 'P'
                && bytes[2] == 'D' && bytes[3] == 'F';
        return cabecera || "application/pdf".equalsIgnoreCase(documento.getMime())
                || documento.getNombre().toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    public static boolean esImagen(DocumentoEntrada documento) {
        String nombre = documento.getNombre().toLowerCase(Locale.ROOT);
        return documento.getMime().toLowerCase(Locale.ROOT).startsWith("image/")
                || nombre.matches(".*\\.(jpe?g|png|gif|webp|bmp|heic|heif)$");
    }

    /** Los documentos que el clasificador dio a ese tipo; todos los legibles si no dijo ninguno que exista. */
    private static List<DocumentoParaIa> delReparto(Reparto reparto, List<DocumentoParaIa> legibles) {
        List<Integer> pedidos = reparto.documentos() == null ? List.of() : reparto.documentos();
        List<DocumentoParaIa> suyos = legibles.stream()
                .filter(documento -> pedidos.contains(documento.indice()))
                .toList();
        return suyos.isEmpty() ? legibles : suyos;
    }

    /**
     * Los documentos de una propuesta: los que el modelo dice, si son de los
     * que se le mandaron; si no dice ninguno que valga, todos los de su
     * reparto. Una propuesta nunca se queda sin el original del que sale.
     */
    private static List<Long> documentosDe(JsonNode elemento, List<DocumentoParaIa> suyos,
                                           List<DocumentoEntrada> deLaEntrada, List<Long> todos) {
        if (suyos.isEmpty()) {
            return todos;
        }
        List<Integer> mandados = suyos.stream().map(DocumentoParaIa::indice).toList();
        List<Long> dichos = new ArrayList<>();
        for (JsonNode numero : elemento.path("documentos")) {
            int indice = numero.asInt(-1);
            if (mandados.contains(indice)) {
                Long id = deLaEntrada.get(indice - 1).getId();
                if (!dichos.contains(id)) {
                    dichos.add(id);
                }
            }
        }
        return dichos.isEmpty() ? mandados.stream().map(indice -> deLaEntrada.get(indice - 1).getId()).toList()
                : dichos;
    }

    private Borrador vacio(TipoPropuesta tipo, Trabajo trabajo, List<Long> documentosDeLaEntrada) {
        return new Borrador(tipo.clave(), tipo.nombre() + " · " + rotulo(trabajo), json(tipo.datosVacios()), "[]",
                documentosDeLaEntrada);
    }

    private Borrador sinClasificar(Trabajo trabajo, List<Long> documentosDeLaEntrada) {
        return new Borrador(null, rotulo(trabajo), "{}", "[]", documentosDeLaEntrada);
    }

    /** Con qué se nombra una entrada en la lista cuando la IA no le ha puesto título: su asunto o su primer fichero. */
    private static String rotulo(Trabajo trabajo) {
        if (!blanco(trabajo.asunto())) {
            return "«" + trabajo.asunto() + "»";
        }
        return trabajo.documentos().isEmpty() ? "Texto sin ficheros" : trabajo.documentos().get(0).getNombre();
    }

    private void guardar(Long id, Resultado resultado, List<LlamadaIa> hechas) {
        llamadas.saveAll(hechas);
        EntradaPropuesta entrada = entradas.findById(id).orElse(null);
        if (entrada == null || entrada.getEstado() != EstadoEntrada.LEYENDO) {
            return;
        }
        for (Borrador borrador : resultado.borradores()) {
            PropuestaIa propuesta = propuestas.save(new PropuestaIa(id, borrador.tipo(), borrador.titulo(),
                    borrador.datos(), borrador.avisos()));
            for (Long documento : borrador.documentos()) {
                enlaces.save(new PropuestaDocumento(propuesta.getId(), documento));
            }
        }
        entrada.leida(resultado.avisos().isEmpty() ? null : json(resultado.avisos()));
    }

    private void apuntarFallo(Long id, String mensaje, boolean definitivo, List<LlamadaIa> hechas) {
        llamadas.saveAll(hechas);
        entradas.findById(id).ifPresent(entrada -> {
            if (definitivo) {
                entrada.fallida(mensaje);
                dejarRespaldo(entrada);
            } else {
                entrada.pendienteTrasFallo(mensaje);
            }
        });
    }

    /**
     * Una entrada que no se ha podido leer no puede ser un callejón sin
     * salida: reintentar puede dar el mismo error (y volver a cobrarlo), y
     * sin una propuesta no hay formulario que rellenar ni forma de abrir sus
     * documentos. Se le deja la misma propuesta que cuando no hay IA: la del
     * tipo que venía fijado, en blanco, o una sin clasificar, con todos sus
     * documentos. Si se reintenta y sale bien, lo leído la sustituye.
     */
    private void dejarRespaldo(EntradaPropuesta entrada) {
        if (!propuestas.findByEntradaIdAndEstado(entrada.getId(), EstadoPropuesta.PENDIENTE).isEmpty()) {
            return;
        }
        List<ResumenDocumento> suyos = documentos.resumenes(List.of(entrada.getId()));
        String rotulo = !blanco(entrada.getAsunto()) ? "«" + entrada.getAsunto() + "»"
                : suyos.isEmpty() ? "Texto sin ficheros" : suyos.get(0).nombre();
        Optional<TipoPropuesta> fijado = tipos.porClave(entrada.getTipoPedido());
        PropuestaIa respaldo = propuestas.save(fijado
                .map(tipo -> new PropuestaIa(entrada.getId(), tipo.clave(), tipo.nombre() + " · " + rotulo,
                        json(tipo.datosVacios()), "[]"))
                .orElseGet(() -> new PropuestaIa(entrada.getId(), null, rotulo, "{}", "[]")));
        suyos.forEach(documento -> enlaces.save(new PropuestaDocumento(respaldo.getId(), documento.id())));
    }

    /**
     * Si algo inesperado ha parado la lectura, que se vea como error y no «Leyendo…». No se reintenta: un fallo del
     * programa se repetiría, gastando IA.
     *
     * @return si ha quedado marcada (y hay que avisar de que ha terminado)
     */
    private boolean dejarFallida(Long id, Throwable fallo) {
        try {
            transaccion.executeWithoutResult(estado -> apuntarFallo(id,
                    recortar("Error inesperado al leer: " + textoDe(fallo)), true, List.of()));
            return true;
        } catch (RuntimeException otro) {
            LOG.warn("Tampoco se ha podido marcar como fallida la entrada {}", id, otro);
            return false;
        }
    }

    private static LlamadaIa llamada(Long entradaId, PasoIa paso, String tipo, String modelo, Uso uso) {
        Uso elUso = uso == null ? new Uso(0, 0, 0, 0, 0) : uso;
        return new LlamadaIa(entradaId, paso, tipo, modelo, elUso.entrada(), elUso.salida(), elUso.cacheLeidos(),
                elUso.cacheEscritos(), elUso.segundos());
    }

    private String json(Object valor) {
        try {
            return mapper.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se ha podido escribir el JSON de una propuesta", e);
        }
    }

    private static String mensajeDe(Throwable fallo) {
        return recortar(textoDe(fallo));
    }

    private static String textoDe(Throwable fallo) {
        String mensaje = fallo.getMessage();
        return mensaje == null || mensaje.isBlank() ? fallo.getClass().getSimpleName() : mensaje.strip();
    }

    private static String recortar(String texto) {
        return texto.length() <= LARGO_ERROR ? texto : texto.substring(0, LARGO_ERROR);
    }

    private static boolean blanco(String texto) {
        return texto == null || texto.isBlank();
    }
}
