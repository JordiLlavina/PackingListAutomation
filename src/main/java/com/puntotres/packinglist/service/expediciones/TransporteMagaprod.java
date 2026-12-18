package com.puntotres.packinglist.service.expediciones;

import java.io.IOException;
import java.net.URI;
import java.util.List;

/**
 * Lo único que el adaptador necesita de la red para hablar con el programa de
 * expediciones del ERP (wicketmagaprod): pedir una página y enviar un
 * formulario. Una instancia es UNA conexión: guarda su propia cookie de sesión
 * ({@code JSESSIONID}), porque el programa es una aplicación Wicket que lleva
 * todo el estado en el servidor.
 *
 * <p>No sigue redirecciones: cada formulario de Wicket contesta un 302 a la
 * página siguiente y {@link ConexionMagaprod} las sigue a mano, para saber
 * siempre en qué página está. Existe como interfaz para que los tests
 * contesten con las páginas de {@code ejemplos/expediciones} sin red.
 */
public interface TransporteMagaprod {

    Respuesta get(URI uri) throws IOException;

    /** Envía el formulario como {@code application/x-www-form-urlencoded} en UTF-8. */
    Respuesta post(URI uri, List<Campo> campos) throws IOException;

    /** Un campo del formulario, en el orden en que se envía. */
    record Campo(String nombre, String valor) {
    }

    /**
     * @param estado   código HTTP
     * @param location cabecera {@code Location} de una redirección, o {@code null}
     * @param cuerpo   los bytes tal como llegan: la codificación se decide al leerlos
     *                 ({@link PaginaMagaprod#decodificar})
     */
    record Respuesta(int estado, String location, byte[] cuerpo) {

        public boolean esRedireccion() {
            return estado >= 300 && estado < 400 && location != null;
        }
    }
}
