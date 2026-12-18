package com.puntotres.packinglist.service.expediciones;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * El programa del ERP de mentira: cada POST contesta una redirección (como
 * Wicket) y cada GET contesta la siguiente página de la cola, sacada de
 * {@code ejemplos/expediciones}. Apunta todo lo que se le pide.
 */
public class TransporteFalso implements TransporteMagaprod {

    public record Peticion(String metodo, URI uri, List<Campo> campos) {

        public Map<String, String> mapa() {
            return campos.stream().collect(Collectors.toMap(Campo::nombre, Campo::valor, (a, b) -> b,
                    java.util.LinkedHashMap::new));
        }
    }

    public final List<Peticion> peticiones = new ArrayList<>();
    private final Deque<byte[]> paginas = new ArrayDeque<>();
    private int version = 10;
    /** Si no es null, el siguiente POST lanza esta excepción. */
    public IOException fallarSiguientePost;

    public TransporteFalso pagina(String fichero) {
        paginas.add(leer(fichero).getBytes(StandardCharsets.UTF_8));
        return this;
    }

    public TransporteFalso paginaHtml(String html) {
        paginas.add(html.getBytes(StandardCharsets.UTF_8));
        return this;
    }

    public TransporteFalso paginaBytes(byte[] bytes) {
        paginas.add(bytes);
        return this;
    }

    public int pendientes() {
        return paginas.size();
    }

    public List<Peticion> posts() {
        return peticiones.stream().filter(p -> p.metodo.equals("POST")).toList();
    }

    public Peticion ultimoPost() {
        List<Peticion> posts = posts();
        return posts.get(posts.size() - 1);
    }

    @Override
    public Respuesta get(URI uri) {
        peticiones.add(new Peticion("GET", uri, List.of()));
        byte[] cuerpo = paginas.poll();
        if (cuerpo == null) {
            throw new AssertionError("GET inesperado: " + uri);
        }
        return new Respuesta(200, null, cuerpo);
    }

    @Override
    public Respuesta post(URI uri, List<Campo> campos) throws IOException {
        peticiones.add(new Peticion("POST", uri, List.copyOf(campos)));
        if (fallarSiguientePost != null) {
            IOException e = fallarSiguientePost;
            fallarSiguientePost = null;
            throw e;
        }
        return new Respuesta(302, "?wicket:interface=:" + (version++) + "::::", null);
    }

    public static String leer(String fichero) {
        try (InputStream in = TransporteFalso.class.getResourceAsStream("/ejemplos/expediciones/" + fichero)) {
            if (in == null) {
                throw new IllegalArgumentException("No existe el ejemplo " + fichero);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
