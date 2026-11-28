package com.puntotres.packinglist.propuestas;

import java.text.Normalizer;
import java.util.Locale;

/**
 * La palabra o frase clave que fija el tipo de una entrada: lo que la persona
 * escribe como primera línea encima de un reenvío. Se compara sin mayúsculas,
 * acentos ni puntuación, para que «Ficha técnica de piel:» valga.
 */
public final class PalabraClave {

    private PalabraClave() {
    }

    /** En minúsculas, sin acentos, con la puntuación convertida en espacio y los espacios reducidos a uno. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** La primera línea no vacía, recortada; vacío si no hay ninguna. */
    public static String primeraLinea(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.lines().map(String::strip).filter(linea -> !linea.isEmpty()).findFirst().orElse("");
    }

    /** Lo que sigue a la primera línea no vacía, recortado: el resto de lo que escribió la persona. */
    public static String resto(String texto) {
        if (texto == null) {
            return "";
        }
        String[] lineas = texto.split("\\R", -1);
        int primera = 0;
        while (primera < lineas.length && lineas[primera].isBlank()) {
            primera++;
        }
        StringBuilder resto = new StringBuilder();
        for (int i = primera + 1; i < lineas.length; i++) {
            resto.append(lineas[i].stripTrailing()).append('\n');
        }
        return resto.toString().strip();
    }
}
