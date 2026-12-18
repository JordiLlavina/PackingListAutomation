package com.puntotres.packinglist.service.expediciones;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Búsqueda de artículos para el autocompletado, en memoria (veinte mil
 * artículos se recorren en milisegundos, y así cada tecla no es una consulta).
 *
 * <p>Sin mirar mayúsculas ni acentos, y en este orden: el código exacto, los
 * que empiezan por lo tecleado, los que empiezan por lo tecleado sin guiones
 * ni puntos ({@code fpd15} → {@code F-PD1507}), los que lo contienen y, al
 * final, los que llevan todas las palabras en la denominación.
 */
public final class BuscadorArticulos {

    public record Sugerencia(String codigo, String denominacion) {
    }

    private record Entrada(Sugerencia sugerencia, String codigo, String compacto, String texto) {
    }

    private final List<Entrada> entradas;

    public BuscadorArticulos(Collection<Sugerencia> articulos) {
        List<Entrada> lista = new ArrayList<>(articulos.size());
        for (Sugerencia s : articulos) {
            String codigo = normalizar(s.codigo());
            String denominacion = s.denominacion() == null ? "" : normalizar(s.denominacion());
            lista.add(new Entrada(s, codigo, compacto(codigo), codigo + " " + denominacion));
        }
        lista.sort(Comparator.comparing(Entrada::codigo));
        this.entradas = List.copyOf(lista);
    }

    public int tamano() {
        return entradas.size();
    }

    public List<Sugerencia> buscar(String consulta, int maximo) {
        String q = normalizar(consulta == null ? "" : consulta);
        if (q.isEmpty() || maximo <= 0) {
            return List.of();
        }
        String qCompacto = compacto(q);
        String[] palabras = q.split(" ");
        List<List<Sugerencia>> grupos = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>());
        for (Entrada e : entradas) {
            int grupo = grupo(e, q, qCompacto, palabras);
            if (grupo >= 0) {
                grupos.get(grupo).add(e.sugerencia());
            }
        }
        List<Sugerencia> resultado = new ArrayList<>();
        for (List<Sugerencia> g : grupos) {
            for (Sugerencia s : g) {
                if (resultado.size() >= maximo) {
                    return resultado;
                }
                resultado.add(s);
            }
        }
        return resultado;
    }

    /** El código tal como está en el catálogo, si lo tecleado es uno (sin mirar mayúsculas). */
    public java.util.Optional<String> codigoExacto(String tecleado) {
        String q = normalizar(tecleado == null ? "" : tecleado);
        return entradas.stream().filter(e -> e.codigo().equals(q)).map(e -> e.sugerencia().codigo()).findFirst();
    }

    private static int grupo(Entrada e, String q, String qCompacto, String[] palabras) {
        if (e.codigo().equals(q)) {
            return 0;
        }
        if (e.codigo().startsWith(q)) {
            return 1;
        }
        if (!qCompacto.isEmpty() && e.compacto().startsWith(qCompacto)) {
            return 2;
        }
        if (e.codigo().contains(q)) {
            return 3;
        }
        for (String palabra : palabras) {
            if (!e.texto().contains(palabra)) {
                return -1;
            }
        }
        return 4;
    }

    static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase().trim().replaceAll("\\s+", " ");
    }

    private static String compacto(String texto) {
        return texto.replaceAll("[^A-Z0-9]", "");
    }
}
