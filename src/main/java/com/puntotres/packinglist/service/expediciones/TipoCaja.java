package com.puntotres.packinglist.service.expediciones;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Un tipo de caja del desplegable {@code cbTipusCaixa} del programa.
 *
 * <p>El ERP los da en el orden en que se dieron de alta (unos cien) y escritos
 * cada uno a su manera: {@code 44 x 36,5 x 21}, {@code 60 x 26 X 42},
 * {@code 35 x 35 x 13.3}. Aquí se leen las tres medidas como números para
 * ordenarlos de verdad ({@link #ORDEN}) y enseñarlos todos igual
 * ({@link #nombre()}); el {@code id} es lo que se le devuelve al ERP, así que
 * el texto original no se necesita para nada más. Un texto que no son tres
 * números no se adivina: se enseña tal cual y va al final.
 *
 * @param medidas las tres medidas en cm, o vacía si el texto no se entiende
 */
public record TipoCaja(String id, String texto, List<BigDecimal> medidas) {

    /** Por la primera medida, luego la segunda y la tercera; los que no se entienden, al final y por texto. */
    public static final Comparator<TipoCaja> ORDEN = (a, b) -> {
        if (a.medidas.isEmpty() || b.medidas.isEmpty()) {
            if (a.medidas.isEmpty() != b.medidas.isEmpty()) {
                return a.medidas.isEmpty() ? 1 : -1;
            }
            return a.texto.compareToIgnoreCase(b.texto);
        }
        for (int i = 0; i < 3; i++) {
            int c = a.medidas.get(i).compareTo(b.medidas.get(i));
            if (c != 0) {
                return c;
            }
        }
        return a.id.compareTo(b.id);
    };

    public static TipoCaja de(String id, String texto) {
        String limpio = texto == null ? "" : texto.trim().replaceAll("\\s+", " ");
        return new TipoCaja(id, limpio, medidasDe(limpio));
    }

    /**
     * Si tiene las mismas tres medidas, en el mismo orden, que el texto
     * ({@code 60x40x40}, {@code 60 x 40 x 40}): así se reconocen las cajas más
     * usadas aunque el ERP las escriba a su manera. Un texto que no son tres
     * medidas no se parece a nada.
     */
    public boolean mismasMedidasQue(String otro) {
        List<BigDecimal> suyas = medidasDe(otro == null ? "" : otro.trim());
        if (medidas.isEmpty() || suyas.isEmpty()) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if (medidas.get(i).compareTo(suyas.get(i)) != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Las cajas más usadas delante, cada grupo en el orden en que llega
     * (normalmente ya ordenado por {@link #ORDEN}).
     *
     * @param masUsadas las medidas de las más usadas, como {@code 60 x 40 x 40}
     */
    public static List<TipoCaja> masUsadasPrimero(List<TipoCaja> tipos, List<String> masUsadas) {
        List<TipoCaja> delante = new ArrayList<>();
        List<TipoCaja> detras = new ArrayList<>();
        for (TipoCaja t : tipos) {
            (t.esUnaDe(masUsadas) ? delante : detras).add(t);
        }
        delante.addAll(detras);
        return delante;
    }

    public boolean esUnaDe(List<String> masUsadas) {
        return masUsadas != null && masUsadas.stream().anyMatch(this::mismasMedidasQue);
    }

    /** {@code 60 x 26 x 42}, con coma decimal: igual para todos los tipos. */
    public String nombre() {
        if (medidas.isEmpty()) {
            return texto;
        }
        return medidas.stream()
                .map(m -> m.stripTrailingZeros().toPlainString().replace('.', ','))
                .collect(Collectors.joining(" x "));
    }

    private static List<BigDecimal> medidasDe(String texto) {
        String[] partes = texto.split("[xX×*]");
        if (partes.length != 3) {
            return List.of();
        }
        List<BigDecimal> medidas = new ArrayList<>(3);
        for (String parte : partes) {
            String numero = parte.trim().replace(',', '.');
            if (!numero.matches("\\d+(\\.\\d+)?")) {
                return List.of();
            }
            medidas.add(new BigDecimal(numero));
        }
        return List.copyOf(medidas);
    }
}
