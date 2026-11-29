package com.puntotres.packinglist.propuestas.mcp;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

import jakarta.servlet.http.HttpServletRequest;

/**
 * El MCP para sesiones de Claude: un solo punto, {@code POST /mcp}, que habla
 * JSON-RPC 2.0 con el transporte «Streamable HTTP» del Model Context Protocol
 * en su forma más simple —cada petición recibe su respuesta en JSON, sin
 * sesión ni flujo de eventos—. Está escrito a mano, sin SDK: son cuatro
 * métodos ({@code initialize}, {@code ping}, {@code tools/list},
 * {@code tools/call}) y así no entra una dependencia que mantener.
 *
 * Corre dentro del mismo programa, así que <b>solo funciona desde un PC de la
 * red local</b>, como todo lo demás. No hay nada que entre al servidor desde
 * fuera. Se entra con un token por usuario y PC ({@link TokensClaude}) en la
 * cabecera {@code Authorization: Bearer …}; lo que se haga queda a nombre de
 * ese usuario. La ruta no pasa por la cadena de seguridad de {@code /app} (es
 * de las abiertas, sin CSRF): el token se comprueba aquí, en cada petición.
 *
 * No se ha probado contra un cliente de Claude de verdad: está escrito con la
 * especificación delante y probado con peticiones JSON-RPC a mano.
 */
@RestController
public class ServidorMcp {

    static final String RUTA = "/mcp";

    /** Las versiones del protocolo que se saben hablar; la primera es la que se ofrece si el cliente pide otra. */
    private static final List<String> VERSIONES = List.of("2025-06-18", "2025-03-26", "2024-11-05");

    private static final int NO_ES_JSON_RPC = -32600;
    private static final int METODO_DESCONOCIDO = -32601;
    private static final int PARAMETROS_MALOS = -32602;

    private final TokensClaude tokens;
    private final HerramientasMcp herramientas;
    private final PropuestasProperties props;
    private final ObjectMapper mapper;

    public ServidorMcp(TokensClaude tokens, HerramientasMcp herramientas, PropuestasProperties props,
                       ObjectMapper mapper) {
        this.tokens = tokens;
        this.herramientas = herramientas;
        this.props = props;
        this.mapper = mapper;
    }

    /** No hay flujo de eventos que abrir: el protocolo pide contestar 405 a quien lo intente. */
    @GetMapping(RUTA)
    public ResponseEntity<Void> sinFlujo() {
        if (!props.getMcp().isActivo()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).header(HttpHeaders.ALLOW, "POST").build();
    }

    @PostMapping(path = RUTA, consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JsonNode> recibir(@RequestBody JsonNode mensaje,
                                            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                                            String autorizacion,
                                            HttpServletRequest peticion) {
        if (!props.getMcp().isActivo()) {
            return ResponseEntity.notFound().build();
        }
        if (!mismoOrigen(peticion)) {
            // Una página abierta en el navegador de alguien de la red no puede hablar con esto en su nombre.
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Optional<QuienAcepta> quien = tokens.deQuien(token(autorizacion));
        if (quien.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"puntotres\"")
                    .body(mapper.createObjectNode().put("mensaje", "Falta el token de Claude, o ya no vale: lo crea "
                            + "el admin en la pestaña Usuarios de la app de modelos."));
        }
        if (!mensaje.isObject() || !"2.0".equals(mensaje.path("jsonrpc").asText())) {
            return ResponseEntity.badRequest().body(fallo(null, NO_ES_JSON_RPC, "Se espera un mensaje JSON-RPC 2.0 "
                    + "(uno por petición, no una lista)."));
        }
        JsonNode id = mensaje.get("id");
        String metodo = mensaje.path("method").asText("");
        if (id == null || id.isNull()) {
            // Una notificación (notifications/initialized, cancelled…) o una respuesta: no espera nada de vuelta.
            return ResponseEntity.accepted().build();
        }
        JsonNode parametros = mensaje.path("params");
        return switch (metodo) {
            case "initialize" -> ResponseEntity.ok(bien(id, inicio(parametros)));
            case "ping" -> ResponseEntity.ok(bien(id, mapper.createObjectNode()));
            case "tools/list" -> {
                ObjectNode lista = mapper.createObjectNode();
                lista.set("tools", herramientas.lista());
                yield ResponseEntity.ok(bien(id, lista));
            }
            case "tools/call" -> {
                String nombre = parametros.path("name").asText("");
                if (nombre.isEmpty()) {
                    yield ResponseEntity.ok(fallo(id, PARAMETROS_MALOS, "Falta «name»: qué herramienta llamar."));
                }
                yield ResponseEntity.ok(bien(id, herramientas.llamar(nombre, parametros.get("arguments"),
                        quien.get())));
            }
            default -> ResponseEntity.ok(fallo(id, METODO_DESCONOCIDO, "Este servidor no tiene «" + metodo + "»."));
        };
    }

    private ObjectNode inicio(JsonNode parametros) {
        String pedida = parametros.path("protocolVersion").asText("");
        ObjectNode resultado = mapper.createObjectNode();
        resultado.put("protocolVersion", VERSIONES.contains(pedida) ? pedida : VERSIONES.get(0));
        resultado.putObject("capabilities").putObject("tools").put("listChanged", false);
        resultado.putObject("serverInfo").put("name", "puntotres-propuestas").put("title", "Puntotres · propuestas")
                .put("version", "1.0");
        resultado.put("instructions", "Herramientas de Puntotres (marroquinería) para buscar modelos y pieles y "
                + "para PROPONER altas: fichas de piel, prototipos, modelos nuevos y órdenes al taller. Proponer no "
                + "escribe nada: deja una propuesta pendiente. Enseña siempre la propuesta a la persona, con sus "
                + "avisos, y llama a aceptar_propuesta solo cuando haya dicho que sí. No inventes datos: lo que no "
                + "sepas va vacío.");
        return resultado;
    }

    private ObjectNode bien(JsonNode id, JsonNode resultado) {
        ObjectNode respuesta = mapper.createObjectNode().put("jsonrpc", "2.0");
        respuesta.set("id", id);
        respuesta.set("result", resultado);
        return respuesta;
    }

    private ObjectNode fallo(JsonNode id, int codigo, String mensaje) {
        ObjectNode respuesta = mapper.createObjectNode().put("jsonrpc", "2.0");
        respuesta.set("id", id == null ? mapper.nullNode() : id);
        respuesta.putObject("error").put("code", codigo).put("message", mensaje);
        return respuesta;
    }

    private static String token(String autorizacion) {
        if (autorizacion == null || !autorizacion.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        return autorizacion.substring(7).strip();
    }

    /**
     * Un cliente de Claude no manda {@code Origin}; un navegador sí. Si viene
     * y no es el del propio servidor, es una página de otro sitio intentando
     * hablar con el MCP desde el navegador de alguien de la red.
     */
    private static boolean mismoOrigen(HttpServletRequest peticion) {
        String origen = peticion.getHeader(HttpHeaders.ORIGIN);
        if (origen == null || origen.isBlank()) {
            return true;
        }
        try {
            URI uri = new URI(origen);
            int puerto = uri.getPort() != -1 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
            return uri.getHost() != null && uri.getHost().equalsIgnoreCase(peticion.getServerName())
                    && puerto == peticion.getServerPort();
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
