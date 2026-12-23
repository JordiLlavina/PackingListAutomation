package com.puntotres.packinglist.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.config.ClienteConfig;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.FicheroExcel;
import com.puntotres.packinglist.persistence.TemporadaGuardada;
import com.puntotres.packinglist.propuestas.FotosCandidatas;
import com.puntotres.packinglist.propuestas.FotosCandidatas.Candidata;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.Propuestas.Detalle;
import com.puntotres.packinglist.propuestas.Propuestas.FiltroLista;
import com.puntotres.packinglist.propuestas.Propuestas.NuevaEntrada;
import com.puntotres.packinglist.propuestas.TiposPropuesta;
import com.puntotres.packinglist.propuestas.correo.CanalCorreo;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.PasoIa;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;

/**
 * La bandeja de propuestas de la IA ({@code /propuestas}): soltar ficheros,
 * ver lo que la IA propone y aceptarlo o descartarlo. Sin login, como el resto
 * de la app del menú: se ve desde cualquier equipo de la red local.
 *
 * La pantalla no sabe de pieles: el formulario de cada propuesta lo pone su
 * tipo (un fragmento de Thymeleaf) y lo que la persona teclea vuelve como JSON,
 * que se monta sobre los datos guardados. El prototipo y el modelo nuevo se
 * aceptan aquí sin usuario (decisión del usuario, hasta el login de Microsoft);
 * para su formulario están las temporadas de un cliente y crear una vacía.
 */
@Controller
public class PropuestasController {

    private static final String BASE = "/propuestas";

    /** Las imágenes que se sirven en línea; cualquier otro tipo que declare quien sube se descarga. */
    private static final Set<String> IMAGENES_EN_LINEA = Set.of("image/jpeg", "image/png", "image/gif",
            "image/webp");

    /** Lo que manda la pantalla al aceptar: lo tecleado en el formulario y las claves de las fotos marcadas. */
    public record Aceptacion(ObjectNode datos, List<String> fotos) {
    }

    /** Una temporada de un cliente, para el desplegable del formulario de un modelo. */
    public record TemporadaDto(Long id, String cliente, String temporada) {
    }

    /** Una temporada nueva, vacía: solo su nombre (ningún excel es obligatorio; se adjuntan en /temporadas). */
    public record NuevaTemporada(String cliente, String temporada) {
    }

    private final Propuestas propuestas;
    private final TiposPropuesta tipos;
    private final LectorIa lector;
    private final AjustesIa ajustes;
    private final FotosCandidatas candidatas;
    private final CanalCorreo correo;
    private final ArchivoTemporadas temporadas;
    private final CatalogoClientes clientes;
    private final ObjectMapper mapper;

    public PropuestasController(Propuestas propuestas, TiposPropuesta tipos, LectorIa lector, AjustesIa ajustes,
                                FotosCandidatas candidatas, CanalCorreo correo, ArchivoTemporadas temporadas,
                                CatalogoClientes clientes, ObjectMapper mapper) {
        this.mapper = mapper;
        this.correo = correo;
        this.temporadas = temporadas;
        this.clientes = clientes;
        this.propuestas = propuestas;
        this.tipos = tipos;
        this.lector = lector;
        this.ajustes = ajustes;
        this.candidatas = candidatas;
    }

    // --- La bandeja ---

    @GetMapping(BASE)
    public String bandeja(@RequestParam(required = false) String ver, Model model) {
        FiltroLista filtro = filtro(ver);
        model.addAttribute("entradas", propuestas.lista(filtro));
        model.addAttribute("ver", filtro.name().toLowerCase(Locale.ROOT));
        model.addAttribute("pendientes", propuestas.pendientes());
        model.addAttribute("leyendo", propuestas.leyendo().stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(",")));
        model.addAttribute("tipos", tipos.todos());
        model.addAttribute("iaDisponible", lector.disponible());
        model.addAttribute("maxAdjuntos", Propuestas.MAX_ADJUNTOS);
        model.addAttribute("estadoBuzon", correo.estado());
        return "propuestas";
    }

    /** Lo que la bandeja pregunta mientras hay algo leyéndose, para refrescarse sola cuando termina. */
    @GetMapping(BASE + "/estado")
    @ResponseBody
    public Map<String, Object> estado() {
        return Map.of("leyendo", propuestas.leyendo(), "pendientes", propuestas.pendientes());
    }

    /** Los ficheros soltados en la pantalla. El tamaño se mira ANTES de leer los bytes: el multipart admite 1 GB. */
    @PostMapping(BASE + "/entrada")
    public String entrada(@RequestParam(name = "ficheros", required = false) List<MultipartFile> ficheros,
                          @RequestParam(required = false) String tipo,
                          @RequestParam(required = false) String instruccion, RedirectAttributes redirect) {
        List<MultipartFile> subidos = ficheros == null ? List.of() : ficheros.stream()
                .filter(fichero -> !fichero.isEmpty()).toList();
        try {
            if (subidos.isEmpty()) {
                throw new IllegalArgumentException("Elige o suelta al menos un fichero.");
            }
            if (subidos.size() > Propuestas.MAX_ADJUNTOS) {
                throw new IllegalArgumentException("Se pueden mandar hasta " + Propuestas.MAX_ADJUNTOS
                        + " ficheros de una vez y has elegido " + subidos.size() + ".");
            }
            List<Adjunto> adjuntos = new ArrayList<>();
            for (MultipartFile fichero : subidos) {
                String nombre = Propuestas.soloNombre(fichero.getOriginalFilename());
                if (fichero.getSize() > Propuestas.MAX_BYTES_ADJUNTO) {
                    throw new IllegalArgumentException("«" + nombre + "» pesa más de "
                            + Propuestas.MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB.");
                }
                adjuntos.add(new Adjunto(nombre, fichero.getContentType(), fichero.getBytes()));
            }
            propuestas.recibir(new NuevaEntrada(CanalEntrada.FICHERO, null, null, null, null, null, instruccion,
                    tipo, adjuntos));
            redirect.addFlashAttribute("mensaje", lector.disponible()
                    ? "Recibido. La IA lo está leyendo: la propuesta aparecerá aquí en un momento."
                    : "Recibido. La lectura con IA no está configurada: abre la propuesta y rellénala a mano.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("mensajeError", e.getMessage());
        } catch (IOException e) {
            redirect.addFlashAttribute("mensajeError", "No se ha podido leer un fichero: vuelve a intentarlo.");
        }
        return "redirect:" + BASE;
    }

    @PostMapping(BASE + "/entrada/{id}/reintentar")
    public String reintentar(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            propuestas.reintentar(id);
            redirect.addFlashAttribute("mensaje", "Se está volviendo a leer.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:" + BASE;
    }

    // --- Una propuesta ---

    @GetMapping(BASE + "/{id:\\d+}")
    public String detalle(@PathVariable Long id, Model model) {
        Detalle detalle = propuestas.detalle(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("detalle", detalle);
        model.addAttribute("tipos", tipos.todos());
        model.addAttribute("iaDisponible", lector.disponible());
        model.addAttribute("lecturas", detalle.llamadas().stream().map(this::lectura).toList());
        if (detalle.tipo() != null) {
            String[] fragmento = detalle.tipo().fragmento().split("::");
            model.addAttribute("plantillaTipo", fragmento[0].trim());
            model.addAttribute("fragmentoTipo", fragmento[1].trim());
            model.addAllAttributes(detalle.tipo().modeloDeRevision(detalle.datos()));
        }
        return "propuestas-detalle";
    }

    /**
     * Acepta: lo único de esta pantalla que escribe en el sistema. Contesta la
     * dirección de lo creado o, si un dato no vale, un 400 con el motivo y la
     * propuesta sigue pendiente. Las fotos marcadas se preparan antes de abrir
     * la transacción.
     */
    @PostMapping(BASE + "/{id:\\d+}/aceptar")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> aceptar(@PathVariable Long id, @RequestBody Aceptacion cuerpo) {
        Detalle detalle = propuestas.detalle(id).orElse(null);
        if (detalle == null) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "mensaje", "Esa propuesta ya no existe."));
        }
        ObjectNode datos = detalle.datos().deepCopy();
        if (cuerpo.datos() != null) {
            datos.setAll(cuerpo.datos());
        }
        try {
            List<FotoElegida> fotos = candidatas.elegidas(id, cuerpo.fotos());
            String enlace = propuestas.aceptar(id, datos, fotos);
            return ResponseEntity.ok(Map.of("ok", true, "enlace", enlace));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "mensaje", e.getMessage()));
        } catch (IllegalStateException e) {
            return conflicto(id, datos, e.getMessage());
        } catch (DataAccessException e) {
            return conflicto(id, datos, "No se ha podido guardar (¿alguien lo ha dado de alta a la vez?).");
        }
    }

    /**
     * Lo que hay ya no permite aceptar tal cual (esa piel ya existe, alguien la
     * ha aceptado en otra pestaña). <b>Lo tecleado se guarda</b> y se pide a la
     * pantalla que recargue: sin eso, «vuelve a abrir la propuesta» era un
     * callejón sin salida, porque al reabrirla volvía lo leído y con ello el
     * mismo conflicto (elegir «Es CONCERIA TOSCANA» sobre una piel que ese
     * proveedor ya tiene). Recargada, se ve como lo que ahora es.
     */
    private ResponseEntity<Map<String, Object>> conflicto(Long id, ObjectNode datos, String mensaje) {
        try {
            propuestas.guardarDatos(id, datos);
        } catch (IllegalArgumentException | IllegalStateException yaResuelta) {
            // Ya no está pendiente: no hay nada que guardar, pero recargar enseña cómo ha quedado.
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("ok", false, "mensaje", mensaje,
                "recargar", true));
    }

    @PostMapping(BASE + "/{id:\\d+}/descartar")
    public String descartar(@PathVariable Long id, @RequestParam(required = false) String motivo,
                            RedirectAttributes redirect) {
        try {
            propuestas.descartar(id, motivo);
            redirect.addFlashAttribute("mensaje", "Propuesta descartada. No se ha guardado nada.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:" + BASE;
    }

    @PostMapping(BASE + "/{id:\\d+}/tipo")
    public String cambiarTipo(@PathVariable Long id, @RequestParam String tipo, RedirectAttributes redirect) {
        try {
            if (propuestas.cambiarTipo(id, tipo)) {
                redirect.addFlashAttribute("mensaje", "Se está volviendo a leer con ese tipo: la propuesta "
                        + "aparecerá aquí en un momento.");
                return "redirect:" + BASE;
            }
            return "redirect:" + BASE + "/" + id;
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("mensajeError", e.getMessage());
            return "redirect:" + BASE;
        }
    }

    @PostMapping(BASE + "/{id:\\d+}/borrar")
    public String borrar(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            propuestas.borrar(id);
            redirect.addFlashAttribute("mensaje", "Propuesta borrada del historial.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:" + BASE + "?ver=descartadas";
    }

    // --- Temporadas, para el formulario de un modelo ---

    /**
     * Las temporadas guardadas de un cliente. El formulario las vuelve a pedir
     * al volver a la pestaña: quien crea una en {@code /temporadas} (el lápiz
     * la abre en otra) la ve sin recargar.
     */
    @GetMapping(BASE + "/temporadas")
    @ResponseBody
    public List<TemporadaDto> temporadasDe(@RequestParam String cliente) {
        return temporadas.activasDe(cliente).stream()
                .map(resumen -> new TemporadaDto(resumen.id(), cliente, resumen.temporada())).toList();
    }

    /**
     * Crea vacía la temporada que nombra la ficha y el cliente no tiene, como
     * el alta a mano de {@code /temporadas} sin excels. Sin login, como esa
     * pantalla: la de {@code /api/temporadas} pide la sesión de la app.
     */
    @PostMapping(BASE + "/temporadas")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> crearTemporada(@RequestBody NuevaTemporada nueva) {
        String nombre = nueva == null || nueva.temporada() == null ? "" : nueva.temporada().strip();
        ClienteConfig config = nueva == null || nueva.cliente() == null ? null
                : clientes.clientePara(nueva.cliente().strip()).orElse(null);
        if (config == null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "Elige antes el cliente."));
        }
        String cliente = nueva.cliente().strip();
        if (nombre.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "Escribe el nombre de la temporada."));
        }
        if (temporadas.yaExiste(cliente, nombre, null)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje", "Ya existe la temporada "
                    + nombre + " de " + config.getNombre() + (temporadas.existeInactiva(cliente, nombre)
                    ? ", pero está inactiva: actívala en Temporadas y ficheros." : ": elígela en la lista.")));
        }
        TemporadaGuardada guardada = temporadas.guardar(null, cliente, nombre, (FicheroExcel) null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", guardada.getId(), "cliente", cliente,
                "temporada", guardada.getTemporada()));
    }

    // --- Documentos e imágenes ---

    /**
     * Añade a mano la ficha técnica o fotos a una propuesta pendiente, desde
     * su detalle (petición del usuario, diciembre de 2026: «como se hace en
     * otros sitios»). La pantalla recarga después para enseñarlos, así que
     * manda también lo tecleado en el formulario ({@code datos}, JSON) y se
     * guarda antes: subir una foto no puede borrar lo corregido.
     */
    @PostMapping(BASE + "/{id:\\d+}/documentos")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> subirDocumentos(@PathVariable Long id,
            @RequestParam(name = "ficheros", required = false) List<MultipartFile> ficheros,
            @RequestParam(required = false) String datos) {
        List<MultipartFile> subidos = ficheros == null ? List.of() : ficheros.stream()
                .filter(fichero -> !fichero.isEmpty()).toList();
        try {
            List<Adjunto> adjuntos = new ArrayList<>();
            for (MultipartFile fichero : subidos) {
                String nombre = Propuestas.soloNombre(fichero.getOriginalFilename());
                if (fichero.getSize() > Propuestas.MAX_BYTES_ADJUNTO) {
                    throw new IllegalArgumentException("«" + nombre + "» pesa más de "
                            + Propuestas.MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB.");
                }
                adjuntos.add(new Adjunto(nombre, fichero.getContentType(), fichero.getBytes()));
            }
            List<String> guardados = propuestas.adjuntarDesdeElMenu(id, adjuntos);
            guardarLoTecleado(id, datos);
            return ResponseEntity.ok(Map.of("ok", true, "guardados", guardados));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "mensaje", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false,
                    "mensaje", "No se ha podido leer un fichero: vuelve a intentarlo."));
        }
    }

    /** Lo tecleado, montado sobre lo guardado como al aceptar. Un JSON que no se entiende no se guarda. */
    private void guardarLoTecleado(Long id, String datos) {
        if (datos == null || datos.isBlank()) {
            return;
        }
        Detalle detalle = propuestas.detalle(id).orElse(null);
        try {
            if (detalle != null && mapper.readTree(datos) instanceof ObjectNode tecleado) {
                ObjectNode montado = detalle.datos().deepCopy();
                montado.setAll(tecleado);
                propuestas.guardarDatos(id, montado);
            }
        } catch (IOException noEsJson) {
            // Los ficheros ya están guardados; lo tecleado se pierde, pero no se inventa.
        }
    }

    /**
     * Un documento de una entrada. Solo un PDF y las imágenes corrientes se
     * abren en el navegador; cualquier otra cosa se descarga como binario: el
     * tipo lo declara quien manda el fichero, y un HTML servido en línea sería
     * una página de este mismo sitio.
     *
     * El detalle no enmarca el PDF (petición del usuario, diciembre de 2026:
     * solo el enlace, como en la carga en batería), y esta dirección tampoco
     * se dejaría: Spring Security pone {@code X-Frame-Options: DENY} a toda la
     * aplicación y pisa lo que diga el controlador.
     */
    @GetMapping(BASE + "/documento/{documentoId}")
    public ResponseEntity<byte[]> documento(@PathVariable Long documentoId) {
        DocumentoEntrada documento = propuestas.documento(documentoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String mime = documento.getMime().toLowerCase(Locale.ROOT);
        boolean pdf = MediaType.APPLICATION_PDF_VALUE.equals(mime);
        boolean imagen = IMAGENES_EN_LINEA.contains(mime);
        return ResponseEntity.ok()
                .contentType(pdf ? MediaType.APPLICATION_PDF
                        : imagen ? MediaType.parseMediaType(mime) : MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.builder(pdf || imagen ? "inline"
                        : "attachment").filename(documento.getNombre(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(documento.getContenido());
    }

    /**
     * Una imagen adjunta como se va a guardar: JPEG, reducida y enderezada. Es
     * lo que se enseña entre las fotos candidatas, y no el original, porque una
     * HEIC del móvil no la pinta el navegador.
     */
    @GetMapping(BASE + "/documento/{documentoId}/jpeg")
    public ResponseEntity<byte[]> documentoEnJpeg(@PathVariable Long documentoId) {
        return candidatas.adjuntaEnJpeg(documentoId)
                .map(jpeg -> ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                        .cacheControl(CacheControl.noStore()).body(jpeg))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Las imágenes entre las que elegir las fotos: se sacan por fetch, para no
     * frenar la página. Con {@code documento}, solo las de ese documento (el
     * emergente de «Elegir sus fotos» de un PDF); con {@code adjuntas=true},
     * solo las imágenes adjuntas, sin abrir ningún PDF; sin nada, todas.
     */
    @GetMapping(BASE + "/{id:\\d+}/candidatas")
    @ResponseBody
    public List<Candidata> candidatas(@PathVariable Long id, @RequestParam(required = false) Long documento,
                                      @RequestParam(defaultValue = "false") boolean adjuntas) {
        if (documento != null) {
            return candidatas.delDocumento(id, documento);
        }
        return adjuntas ? candidatas.adjuntas(id) : candidatas.de(id);
    }

    @GetMapping(BASE + "/candidata/{lote}/{clave}")
    public ResponseEntity<byte[]> candidata(@PathVariable String lote, @PathVariable String clave) {
        return candidatas.incrustada(lote, clave)
                .map(png -> ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                        .cacheControl(CacheControl.noStore()).body(png))
                .orElse(ResponseEntity.notFound().build());
    }

    // --- Ayudas ---

    private static FiltroLista filtro(String ver) {
        try {
            return ver == null || ver.isBlank() ? FiltroLista.PENDIENTES
                    : FiltroLista.valueOf(ver.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException desconocido) {
            return FiltroLista.PENDIENTES;
        }
    }

    /** «Leída con Opus 5.5 · 11 s · 0,14 $»: con qué se leyó, para juzgar un modelo propuesta a propuesta. */
    private String lectura(LlamadaIa llamada) {
        Double importe = ajustes.importe(llamada);
        return (llamada.getPaso() == PasoIa.CLASIFICAR ? "Clasificada con " : "Leída con ")
                + ajustes.nombreDe(llamada.getModelo()) + " · "
                + String.format(Locale.forLanguageTag("es"), "%.0f s", llamada.getSegundos())
                + (importe == null ? "" : " · " + String.format(Locale.forLanguageTag("es"),
                        importe < 0.01 ? "%.4f $" : "%.2f $", importe));
    }
}
