package com.puntotres.packinglist.propuestas;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * El registro de los tipos de propuesta: todos los beans {@link TipoPropuesta}
 * que hay en el contenedor. El núcleo, los canales y los ajustes de la IA
 * preguntan aquí; ninguno conoce un tipo concreto.
 *
 * Dos tipos no pueden compartir clave ni palabra clave: la aplicación no
 * arranca, porque una palabra clave que valiera para dos tipos fijaría uno al
 * azar.
 */
@Component
public class TiposPropuesta {

    private final Map<String, TipoPropuesta> porClave = new LinkedHashMap<>();
    private final Map<String, TipoPropuesta> porPalabra = new HashMap<>();

    public TiposPropuesta(List<TipoPropuesta> tipos) {
        for (TipoPropuesta tipo : tipos) {
            if (porClave.putIfAbsent(tipo.clave(), tipo) != null) {
                throw new IllegalStateException("Hay dos tipos de propuesta con la clave " + tipo.clave());
            }
            for (String palabra : tipo.palabrasClave()) {
                String normalizada = PalabraClave.normalizar(palabra);
                TipoPropuesta otro = normalizada.isEmpty() ? null : porPalabra.putIfAbsent(normalizada, tipo);
                if (otro != null && otro != tipo) {
                    throw new IllegalStateException("La palabra clave «" + palabra + "» es de dos tipos de propuesta: "
                            + otro.clave() + " y " + tipo.clave());
                }
            }
        }
    }

    /** Todos, en el orden en que los da el contenedor. */
    public List<TipoPropuesta> todos() {
        return List.copyOf(porClave.values());
    }

    public Optional<TipoPropuesta> porClave(String clave) {
        return clave == null ? Optional.empty() : Optional.ofNullable(porClave.get(clave));
    }

    /** El tipo cuya palabra clave ES esa línea (no el que la contiene), sin mirar mayúsculas, acentos ni puntuación. */
    public Optional<TipoPropuesta> porPalabraClave(String linea) {
        String normalizada = PalabraClave.normalizar(linea);
        return normalizada.isEmpty() ? Optional.empty() : Optional.ofNullable(porPalabra.get(normalizada));
    }
}
