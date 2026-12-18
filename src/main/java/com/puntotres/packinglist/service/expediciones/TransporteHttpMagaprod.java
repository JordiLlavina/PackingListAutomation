package com.puntotres.packinglist.service.expediciones;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/**
 * El transporte de verdad: {@link HttpClient} de Java con su propio gestor de
 * cookies, así que cada instancia es una sesión distinta del programa del ERP
 * (dos personas con el móvil, dos sesiones, como dos navegadores).
 */
public class TransporteHttpMagaprod implements TransporteMagaprod {

    private final HttpClient cliente;
    private final Duration tiempoPeticion;

    public TransporteHttpMagaprod(Duration tiempoConexion, Duration tiempoPeticion) {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        this.cliente = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(tiempoConexion)
                // El programa es HTTP/1.1 viejo: sin negociar HTTP/2.
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.tiempoPeticion = tiempoPeticion;
    }

    @Override
    public Respuesta get(URI uri) throws IOException {
        return enviar(HttpRequest.newBuilder(uri).timeout(tiempoPeticion).GET().build());
    }

    @Override
    public Respuesta post(URI uri, List<Campo> campos) throws IOException {
        String cuerpo = campos.stream()
                .map(c -> codificar(c.nombre()) + "=" + codificar(c.valor()))
                .collect(Collectors.joining("&"));
        return enviar(HttpRequest.newBuilder(uri)
                .timeout(tiempoPeticion)
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo, StandardCharsets.UTF_8))
                .build());
    }

    private Respuesta enviar(HttpRequest peticion) throws IOException {
        try {
            HttpResponse<byte[]> r = cliente.send(peticion, HttpResponse.BodyHandlers.ofByteArray());
            return new Respuesta(r.statusCode(), r.headers().firstValue("Location").orElse(null), r.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrumpido esperando al ERP", e);
        }
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto == null ? "" : texto, StandardCharsets.UTF_8);
    }
}
