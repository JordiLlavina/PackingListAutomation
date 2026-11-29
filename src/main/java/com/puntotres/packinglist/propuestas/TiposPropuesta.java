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
    private final Map<String, TipoPropuesta> porPalabraDirecta = new HashMap<>();

    public TiposPropuesta(List<TipoPropuesta> tipos) {
        registrarClaves(tipos);
        registrarDirectas(tipos);
    }

    private void registrarClaves(List<TipoPropuesta> tipos) {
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

    /**
     * Las frases de envío directo, después de conocer todas las palabras clave: una que fuera también palabra
     * clave normal mandaría sin querer, así que no pueden coincidir.
     */
    private void registrarDirectas(List<TipoPropuesta> tipos) {
        for (TipoPropuesta tipo : tipos) {
            for (String palabra : tipo.palabrasClaveDirectas()) {
                String normalizada = PalabraClave.normalizar(palabra);
                if (normalizada.isEmpty()) {
                    continue;
                }
                TipoPropuesta otro = porPalabraDirecta.putIfAbsent(normalizada, tipo);
                if (porPalabra.containsKey(normalizada) || (otro != null && otro != tipo)) {
                    throw new IllegalStateException("La frase de envío directo «" + palabra
                            + "» ya es una palabra clave");
                }
            }
        }
    }

    /**
     * El tipo cuya frase de <b>envío directo</b> ES esa línea. Se mira antes que la palabra clave normal: quien
     * escribe «orden directa» no quiere una propuesta.
     */
    public Optional<TipoPropuesta> porPalabraClaveDirecta(String linea) {
        String normalizada = PalabraClave.normalizar(linea);
        return normalizada.isEmpty() ? Optional.empty() : Optional.ofNullable(porPalabraDirecta.get(normalizada));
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
