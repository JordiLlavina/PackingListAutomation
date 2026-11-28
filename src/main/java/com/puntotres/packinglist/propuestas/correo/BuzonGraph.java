package com.puntotres.packinglist.propuestas.correo;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.PropuestasProperties;

/**
 * El buzón de verdad: un buzón compartido de Exchange Online, por Microsoft
 * Graph. REST a mano con {@link RestClient} y el flujo <i>client
 * credentials</i> (un servicio sin usuario delante), sin el SDK de Microsoft,
 * como se hizo con Azure Speech.
 *
 * Lo que hace falta del lado de Microsoft está en
 * {@code docs/Propuestas IA/buzon de propuestas y Microsoft - guia para el
 * informatico.md}: el buzón, el registro de aplicación con {@code Mail.ReadWrite}
 * y {@code Mail.Send} <b>limitados a ese buzón</b>, y las cuatro variables
 * {@code BUZON_*}.
 *
 * <b>No se ha probado contra un buzón de verdad</b>: cuando se escribió no
 * existía. Las llamadas son las de la documentación de Graph v1.0 y
 * {@code BuzonGraphTest} comprueba que se hacen como ahí dice, pero el primer
 * sondeo real hay que mirarlo.
 */
public class BuzonGraph implements Buzon {

    static final String LOGIN = "https://login.microsoftonline.com";
    static final String GRAPH = "https://graph.microsoft.com/v1.0";

    /** Los correos que se tratan por vuelta: el resto espera a la siguiente. */
    static final int CORREOS_POR_VUELTA = 20;

    /** Una imagen incrustada en el cuerpo más pequeña que esto es el icono de una firma: no se descarga. */
    static final int ICONO_DE_FIRMA_BYTES = 30 * 1024;

    private static final String ADJUNTO_FICHERO = "#microsoft.graph.fileAttachment";
    private static final String IDENTIFICARSE = "identificarse en Microsoft";

    private final RestClient http;
    private final PropuestasProperties.Correo config;
    private final Map<Carpeta, String> carpetas = new EnumMap<>(Carpeta.class);

    private String token;
    private Instant caducidadToken = Instant.EPOCH;

    public BuzonGraph(RestClient.Builder builder, PropuestasProperties.Correo config) {
        this.http = builder.build();
        this.config = config;
    }

    @Override
    public boolean disponible() {
        return config.configurado();
    }

    @Override
    public List<CorreoRecibido> pendientes() {
        // El cuerpo se pide en texto: sin la cabecera Prefer llega en HTML.
        JsonNode lista = pedir(() -> http.get()
                .uri(GRAPH + "/users/{buzon}/mailFolders/inbox/messages?$select={campos}&$orderby={orden}&$top={tope}",
                        config.getDireccion(),
                        "id,internetMessageId,subject,from,receivedDateTime,body,uniqueBody",
                        "receivedDateTime asc", CORREOS_POR_VUELTA)
                .header("Authorization", "Bearer " + token())
                .header("Prefer", "outlook.body-content-type=\"text\"")
                .retrieve().body(JsonNode.class), "leer la bandeja de entrada");
        List<CorreoRecibido> correos = new ArrayList<>();
        for (JsonNode mensaje : lista.path("value")) {
            JsonNode remitente = mensaje.path("from").path("emailAddress");
            correos.add(new CorreoRecibido(mensaje.path("id").asText(), mensaje.path("internetMessageId").asText(""),
                    remitente.path("name").asText(""), remitente.path("address").asText(""),
                    mensaje.path("subject").asText(""), mensaje.path("body").path("content").asText(""),
                    mensaje.path("uniqueBody").path("content").asText(""),
                    fecha(mensaje.path("receivedDateTime").asText(""))));
        }
        return correos;
    }

    /**
     * Los ficheros adjuntos de un mensaje. Primero la lista, sin contenido,
     * para mirar el tamaño de cada uno ANTES de bajarlo; después, uno a uno.
     *
     * La lista se pide <b>siempre</b>, sin fiarse de {@code hasAttachments}:
     * esa propiedad no cuenta las imágenes pegadas en el cuerpo, y la foto de
     * una ficha mandada desde el móvil llega justo así.
     */
    @Override
    public AdjuntosCorreo adjuntos(String mensajeId) {
        List<Adjunto> adjuntos = new ArrayList<>();
        List<String> demasiadoGrandes = new ArrayList<>();
        JsonNode lista = pedir(() -> http.get()
                .uri(GRAPH + "/users/{buzon}/messages/{id}/attachments?$select={campos}", config.getDireccion(),
                        mensajeId, "id,name,contentType,size,isInline")
                .header("Authorization", "Bearer " + token())
                .retrieve().body(JsonNode.class), "leer los adjuntos de un correo");
        for (JsonNode adjunto : lista.path("value")) {
            if (!ADJUNTO_FICHERO.equals(adjunto.path("@odata.type").asText())) {
                continue;
            }
            String nombre = adjunto.path("name").asText("adjunto");
            String tipo = adjunto.path("contentType").asText("");
            long tamano = adjunto.path("size").asLong(0);
            if (adjunto.path("isInline").asBoolean(false) && tipo.toLowerCase(Locale.ROOT).startsWith("image/")
                    && tamano < ICONO_DE_FIRMA_BYTES) {
                continue;
            }
            if (tamano > Propuestas.MAX_BYTES_ADJUNTO) {
                demasiadoGrandes.add(nombre);
                continue;
            }
            JsonNode entero = pedir(() -> http.get()
                    .uri(GRAPH + "/users/{buzon}/messages/{id}/attachments/{adjunto}", config.getDireccion(),
                            mensajeId, adjunto.path("id").asText())
                    .header("Authorization", "Bearer " + token())
                    .retrieve().body(JsonNode.class), "descargar un adjunto");
            String contenido = entero.path("contentBytes").asText("");
            if (!contenido.isEmpty()) {
                adjuntos.add(new Adjunto(nombre, tipo, Base64.getDecoder().decode(contenido)));
            }
        }
        return new AdjuntosCorreo(adjuntos, demasiadoGrandes);
    }

    @Override
    public void mover(String id, Carpeta carpeta) {
        String destino = carpeta(carpeta);
        pedir(() -> http.post()
                .uri(GRAPH + "/users/{buzon}/messages/{id}/move", config.getDireccion(), id)
                .header("Authorization", "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("destinationId", destino))
                .retrieve().toBodilessEntity(), "mover un correo a " + carpeta.nombre());
    }

    /** El id de la carpeta, que se busca por su nombre y, si no existe, se crea. Se recuerda mientras dure el programa. */
    private synchronized String carpeta(Carpeta carpeta) {
        String conocida = carpetas.get(carpeta);
        if (conocida != null) {
            return conocida;
        }
        JsonNode encontradas = pedir(() -> http.get()
                .uri(GRAPH + "/users/{buzon}/mailFolders?$filter={filtro}&$select={campos}", config.getDireccion(),
                        "displayName eq '" + carpeta.nombre() + "'", "id,displayName")
                .header("Authorization", "Bearer " + token())
                .retrieve().body(JsonNode.class), "buscar la carpeta " + carpeta.nombre());
        String id = encontradas.path("value").path(0).path("id").asText("");
        if (id.isEmpty()) {
            JsonNode creada = pedir(() -> http.post()
                    .uri(GRAPH + "/users/{buzon}/mailFolders", config.getDireccion())
                    .header("Authorization", "Bearer " + token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("displayName", carpeta.nombre()))
                    .retrieve().body(JsonNode.class), "crear la carpeta " + carpeta.nombre());
            id = creada.path("id").asText("");
        }
        if (id.isEmpty()) {
            throw new BuzonFallido("Microsoft no ha dicho cuál es la carpeta " + carpeta.nombre());
        }
        carpetas.put(carpeta, id);
        return id;
    }

    @Override
    public void enviar(String para, String asunto, String texto) {
        Map<String, Object> mensaje = Map.of(
                "subject", asunto,
                "body", Map.of("contentType", "Text", "content", texto),
                "toRecipients", List.of(Map.of("emailAddress", Map.of("address", para))));
        pedir(() -> http.post()
                .uri(GRAPH + "/users/{buzon}/sendMail", config.getDireccion())
                .header("Authorization", "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensaje, "saveToSentItems", true))
                .retrieve().toBodilessEntity(), "enviar la respuesta");
    }

    /** El token de la aplicación; se pide una vez y se reutiliza hasta un minuto antes de caducar. */
    private synchronized String token() {
        if (token != null && Instant.now().isBefore(caducidadToken)) {
            return token;
        }
        MultiValueMap<String, String> formulario = new LinkedMultiValueMap<>();
        formulario.add("client_id", config.getClientId());
        formulario.add("client_secret", config.getClientSecret());
        formulario.add("scope", "https://graph.microsoft.com/.default");
        formulario.add("grant_type", "client_credentials");
        JsonNode respuesta = pedir(() -> http.post()
                .uri(LOGIN + "/{tenant}/oauth2/v2.0/token", config.getTenantId())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formulario)
                .retrieve().body(JsonNode.class), IDENTIFICARSE);
        String nuevo = respuesta.path("access_token").asText("");
        if (nuevo.isEmpty()) {
            throw new BuzonFallido("Microsoft no ha devuelto un token: revisa BUZON_CLIENT_ID y BUZON_CLIENT_SECRET");
        }
        token = nuevo;
        caducidadToken = Instant.now().plusSeconds(Math.max(60, respuesta.path("expires_in").asLong(3600) - 60));
        return token;
    }

    private interface Llamada<T> {
        T hacer();
    }

    /** Hace una llamada y traduce cualquier fallo a uno que se pueda enseñar en la pantalla. */
    private <T> T pedir(Llamada<T> llamada, String que) {
        try {
            T respuesta = llamada.hacer();
            if (respuesta == null) {
                throw new BuzonFallido("Microsoft ha contestado vacío al " + que);
            }
            return respuesta;
        } catch (RestClientResponseException e) {
            HttpStatusCode estado = e.getStatusCode();
            if (estado.value() == 401) {
                // Un token que Microsoft ya no acepta: la vuelta siguiente pide otro.
                caducidadToken = Instant.EPOCH;
            }
            // La pista del secreto, solo donde es verdad: un 401, o un 400 al pedir el token. Cualquier otro 400 es
            // una petición que Microsoft no entiende, y mandar a mirar el secreto sería mandar al sitio equivocado.
            boolean credenciales = estado.value() == 401 || (estado.value() == 400 && IDENTIFICARSE.equals(que));
            String pista = credenciales ? ": Microsoft ha rechazado las credenciales (¿ha caducado el secreto del buzón?)"
                    : switch (estado.value()) {
                case 400 -> ": Microsoft no entiende la petición (es un fallo del programa, no del secreto)";
                case 403 -> ": la aplicación no tiene permiso sobre el buzón";
                case 404 -> ": no existe (¿es correcta BUZON_DIRECCION?)";
                default -> "";
            };
            throw new BuzonFallido("No se ha podido " + que + " (HTTP " + estado.value() + ")" + pista, e);
        } catch (RestClientException e) {
            throw new BuzonFallido("No se ha podido " + que + ": no se llega a Microsoft", e);
        }
    }

    /** La fecha de Graph (UTC) en la hora de este equipo. */
    private static LocalDateTime fecha(String texto) {
        try {
            return OffsetDateTime.parse(texto).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (DateTimeParseException e) {
            return LocalDateTime.now();
        }
    }
}
