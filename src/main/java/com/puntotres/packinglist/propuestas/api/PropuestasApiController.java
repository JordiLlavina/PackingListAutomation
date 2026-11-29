package com.puntotres.packinglist.propuestas.api;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.api.dto.ModeloResumen;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.modelos.service.Adjuntos;
import com.puntotres.packinglist.modelos.service.Modelos;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.propuestas.FotosCandidatas;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.DeLaApp;
import com.puntotres.packinglist.propuestas.Propuestas.Detalle;
import com.puntotres.packinglist.propuestas.mcp.TokensClaude;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.ResumenDocumento;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.Extra;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

/**
 * Las propuestas de la IA vistas desde la app de modelos ({@code /app}): la
 * pestaña «Propuestas» del despacho. Aquí se aceptan los tipos que escriben a
 * nombre de alguien —prototipo, modelo nuevo y orden al taller—, porque aquí
 * sí se sabe quién es: la pantalla del menú no tiene login.
 *
 * Va bajo {@code /api}, así que entra por la cadena de seguridad de la app de
 * modelos (sesión o 401 en JSON, CSRF por cookie) aunque el controlador viva
 * en el paquete de las propuestas: {@code modelos.*} no importa nada de aquí.
 * Los documentos y las candidatas a foto se piden por las rutas del menú
 * ({@code /propuestas/documento/…}, {@code /propuestas/{id}/candidatas}), que
 * son del mismo origen y ya son abiertas.
 */
@RestController
@RequestMapping("/api/propuestas")
@PreAuthorize("hasAnyRole('DESPACHO','ADMIN')")
public class PropuestasApiController {

    private static final String ADMIN = "hasRole('ADMIN')";
    /** Cuántas resueltas se enseñan debajo de las pendientes: las últimas, para ver qué se hizo. */
    private static final int RESUELTAS = 30;
    private static final int MODELOS_AL_BUSCAR = 20;

    private final Propuestas propuestas;
    private final FotosCandidatas candidatas;
    private final Modelos modelos;
    private final Usuarios usuarios;
    private final TokensClaude tokens;
    private final ObjectMapper mapper;

    public PropuestasApiController(Propuestas propuestas, FotosCandidatas candidatas, Modelos modelos,
                                   Usuarios usuarios, TokensClaude tokens, ObjectMapper mapper) {
        this.propuestas = propuestas;
        this.candidatas = candidatas;
        this.modelos = modelos;
        this.usuarios = usuarios;
        this.tokens = tokens;
        this.mapper = mapper;
    }

    /** Una propuesta en la lista. {@code enlace} es la ruta de lo que creó, o null. */
    public record Item(Long id, String tipo, String nombreTipo, String titulo, String estado, LocalDateTime creada,
                       LocalDateTime resueltaEn, String resueltaPor, String canal, String solicitante, String asunto,
                       long avisosARevisar, String enlace) {
    }

    public record Lista(List<Item> pendientes, List<Item> resueltas) {
    }

    public record Documento(Long id, String nombre, String mime, long tamano) {
    }

    /** Una propuesta abierta: sus datos, lo que la pantalla necesita para corregirlos y de dónde salió. */
    public record DetalleDto(Item propuesta, ObjectNode datos, List<AvisoPropuesta> avisos,
                             List<Documento> documentos, Map<String, Object> opciones, String texto,
                             String instruccion) {
    }

    public record Motivo(String motivo) {
    }

    public record Opcion(Long id, String texto) {
    }

    public record TokenNuevo(Long usuarioId, String nombre) {
    }

    // --- Ver ---

    @GetMapping
    public Lista lista() {
        return new Lista(propuestas.pendientesDeLaApp().stream().map(this::item).toList(),
                propuestas.resueltasDeLaApp(RESUELTAS).stream().map(this::item).toList());
    }

    /** El número de la pestaña. */
    @GetMapping("/resumen")
    public Map<String, Long> resumen() {
        return Map.of("pendientes", propuestas.cuantasPendientesDeLaApp());
    }

    @GetMapping("/{id:\\d+}")
    public DetalleDto detalle(@PathVariable Long id) {
        Detalle detalle = propuestas.detalle(id).orElseThrow(() -> new NoSuchElementException("Esa propuesta ya no "
                + "existe."));
        // Solo lo que se le asoció a esta propuesta, salvo que no tenga nada suyo (sin clasificar, de respaldo).
        List<Documento> suyos = detalle.documentos().stream()
                .filter(documento -> detalle.documentosDeLaPropuesta().isEmpty()
                        || detalle.documentosDeLaPropuesta().contains(documento.id()))
                .map(PropuestasApiController::documento).toList();
        return new DetalleDto(item(new DeLaApp(new Propuestas.PropuestaVista(detalle.propuesta(),
                detalle.tipo() == null ? "Sin clasificar" : detalle.tipo().nombre(),
                detalle.avisos().stream().filter(AvisoPropuesta::revisar).count(), detalle.enlace()),
                detalle.entrada())), detalle.datos(), detalle.avisos(), suyos,
                detalle.tipo() == null ? Map.of() : detalle.tipo().modeloDeRevision(detalle.datos()),
                detalle.entrada().getTexto(), detalle.entrada().getInstruccion());
    }

    /** Para elegir a mano el modelo de una orden cuando lo leído no casa con ninguno. */
    @GetMapping("/buscar-modelos")
    public List<Opcion> buscarModelos(@RequestParam(required = false) String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return modelos.listar(new Modelos.Filtro(null, null, null, texto.strip(), null)).stream()
                .limit(MODELOS_AL_BUSCAR)
                .map(modelo -> new Opcion(modelo.id(), describir(modelo))).toList();
    }

    // --- Resolver ---

    /**
     * Acepta a nombre de quien tiene la sesión: es lo que escribe en la app de
     * modelos. Las fotos marcadas y la nota de voz se preparan antes de abrir
     * la transacción. Si lo que hay ya no permite aceptar tal cual (alguien
     * dio de alta ese modelo entretanto), lo tecleado se guarda y la pantalla
     * recarga, como en la del menú.
     */
    @PostMapping("/{id:\\d+}/aceptar")
    public ResponseEntity<Map<String, Object>> aceptar(@PathVariable Long id,
                                                       @RequestParam(required = false) String datos,
                                                       @RequestParam(required = false) List<String> fotos,
                                                       @RequestParam(required = false) MultipartFile nota,
                                                       @RequestParam(required = false) Integer duracionSeg,
                                                       @AuthenticationPrincipal UsuarioActual quien)
            throws IOException {
        Detalle detalle = propuestas.detalle(id).orElseThrow(() -> new NoSuchElementException("Esa propuesta ya no "
                + "existe."));
        ObjectNode losDatos = detalle.datos().deepCopy();
        losDatos.setAll(objeto(datos));
        List<Extra> extras = new ArrayList<>();
        if (nota != null && !nota.isEmpty()) {
            // El tamaño se mira antes de leerla: el multipart admite mucho más de lo que cabe en una orden.
            Adjuntos.comprobarTamano(nota.getOriginalFilename(), nota.getSize());
            extras.add(new Extra(nota.getOriginalFilename() == null ? "nota de voz" : nota.getOriginalFilename(),
                    nota.getContentType(), nota.getBytes(), duracionSeg));
        }
        List<FotoElegida> elegidas = candidatas.elegidas(id, fotos);
        try {
            String enlace = propuestas.aceptar(id, losDatos, elegidas, new ContextoAceptar(de(quien), extras));
            return ResponseEntity.ok(Map.of("enlace", enlace));
        } catch (IllegalStateException e) {
            return conflicto(id, losDatos, e.getMessage());
        } catch (DataAccessException e) {
            return conflicto(id, losDatos, "No se ha podido guardar (¿alguien lo ha dado de alta a la vez?).");
        }
    }

    @PostMapping("/{id:\\d+}/descartar")
    public ResponseEntity<Void> descartar(@PathVariable Long id, @RequestBody(required = false) Motivo cuerpo,
                                          @AuthenticationPrincipal UsuarioActual quien) {
        propuestas.descartar(id, cuerpo == null ? null : cuerpo.motivo(), de(quien));
        return ResponseEntity.noContent().build();
    }

    // --- Tokens de Claude (solo el admin) ---

    @GetMapping("/tokens")
    @PreAuthorize(ADMIN)
    public List<TokensClaude.Vista> tokens() {
        return tokens.lista();
    }

    /** El texto del token solo sale aquí, una vez. */
    @PostMapping("/tokens")
    @PreAuthorize(ADMIN)
    public ResponseEntity<TokensClaude.Creado> crearToken(@RequestBody TokenNuevo nuevo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tokens.crear(nuevo.usuarioId(), nuevo.nombre()));
    }

    @DeleteMapping("/tokens/{id:\\d+}")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> revocarToken(@PathVariable Long id) {
        tokens.revocar(id);
        return ResponseEntity.noContent().build();
    }

    // --- Errores: siempre un JSON con «mensaje», como el resto de /api ---

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> datoQueNoVale(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage() == null ? "Ese dato no vale."
                : e.getMessage()));
    }

    /** Ya no está pendiente, o ya no existe: no hay nada que corregir, solo volver a mirar. */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> yaResuelta(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje", String.valueOf(e.getMessage()),
                "recargar", true));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> noExiste(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("mensaje", String.valueOf(e.getMessage())));
    }

    // --- Ayudas ---

    private ResponseEntity<Map<String, Object>> conflicto(Long id, ObjectNode datos, String mensaje) {
        try {
            propuestas.guardarDatos(id, datos);
        } catch (IllegalArgumentException | IllegalStateException yaResuelta) {
            // Ya no está pendiente: no hay nada que guardar, pero recargar enseña cómo ha quedado.
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje", mensaje, "recargar", true));
    }

    private Item item(DeLaApp deLaApp) {
        PropuestaIa propuesta = deLaApp.vista().propuesta();
        EntradaPropuesta entrada = deLaApp.entrada();
        return new Item(propuesta.getId(), propuesta.getTipo(), deLaApp.vista().nombreTipo(), propuesta.getTitulo(),
                propuesta.getEstado().name(), propuesta.getCreada(), propuesta.getResueltaEn(),
                propuesta.getResueltaPor() == null ? null : usuarios.porId(propuesta.getResueltaPor())
                        .map(Usuario::getNombre).orElse(null),
                entrada.getCanal().name(), entrada.getSolicitanteNombre(), entrada.getAsunto(),
                deLaApp.vista().avisosARevisar(), deLaApp.vista().enlace());
    }

    private static Documento documento(ResumenDocumento resumen) {
        return new Documento(resumen.id(), resumen.nombre(), resumen.mime(), resumen.tamano());
    }

    private static String describir(ModeloResumen modelo) {
        return modelo.cliente() + " " + modelo.referencia()
                + (modelo.nombre() == null || modelo.nombre().isBlank() ? "" : " · " + modelo.nombre());
    }

    private static QuienAcepta de(UsuarioActual quien) {
        return new QuienAcepta(quien.id(), quien.nombre());
    }

    private ObjectNode objeto(String json) {
        if (json == null || json.isBlank()) {
            return mapper.createObjectNode();
        }
        try {
            JsonNode leido = mapper.readTree(json);
            if (leido instanceof ObjectNode objeto) {
                return objeto;
            }
        } catch (JsonProcessingException e) {
            // Cae al mensaje de abajo.
        }
        throw new IllegalArgumentException("Los datos del formulario no se han podido leer.");
    }
}
