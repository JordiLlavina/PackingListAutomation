package com.puntotres.packinglist.propuestas.pieles;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Las unidades de una ficha técnica de piel. La biblioteca guarda siempre m²
 * y €/m², y las pieles se venden muchas veces por pie cuadrado: el modelo
 * copia número y unidad tal como vienen y la cuenta se hace aquí, en Java,
 * donde se puede enseñar.
 *
 * <b>Solo se convierte superficie a superficie</b> (pie² y dm² a m²). Un
 * precio por kilo o por piel, o un mínimo en pieles, no tiene conversión: lo
 * decide quien llama, que deja la casilla vacía y avisa.
 */
public final class ConversorUnidades {

    /** Pies cuadrados que caben en un metro cuadrado. */
    public static final double PIES2_POR_M2 = 10.7639;

    /** Decímetros cuadrados que caben en un metro cuadrado. */
    public static final double DM2_POR_M2 = 100.0;

    public static final String M2 = "m2";
    public static final String FT2 = "ft2";
    public static final String DM2 = "dm2";
    public static final String KG = "kg";
    public static final String PIEL = "piel";
    public static final String MM = "mm";
    public static final String OTRA = "otra";

    private static final Set<String> FORMAS_M2 = Set.of("m2", "mq", "mt2", "mts2", "sqm", "sqmt", "qm",
            "metrocuadrado", "metroscuadrados", "metroquadro", "metriquadri", "squaremeter", "squaremeters",
            "squaremetre", "squaremetres");
    private static final Set<String> FORMAS_FT2 = Set.of("ft2", "sqft", "sf", "sft", "pq", "p2", "pie2", "pies2",
            "piecuadrado", "piescuadrados", "piedequadro", "piediquadri", "piediquadrati", "squarefoot",
            "squarefeet");
    private static final Set<String> FORMAS_DM2 = Set.of("dm2", "dmq", "decimetrocuadrado", "decimetroscuadrados",
            "decimetroquadro", "decimetriquadri");
    private static final Set<String> FORMAS_KG = Set.of("kg", "kgs", "kilo", "kilos", "kilogramo", "kilogramos",
            "chilo", "chili");
    private static final Set<String> FORMAS_PIEL = Set.of("piel", "pieles", "skin", "skins", "hide", "hides",
            "pelle", "pelli", "pieza", "piezas", "pz", "pc", "pcs");
    private static final Set<String> FORMAS_MM = Set.of("mm", "milimetro", "milimetros", "millimetri");

    private ConversorUnidades() {
    }

    /**
     * La unidad escrita de cualquier forma ({@code Sq. Ft.}, {@code pie²},
     * {@code m²}) como una de las de aquí; vacío si no se dijo ninguna y
     * {@link #OTRA} si no se reconoce.
     */
    public static String unidad(String texto) {
        if (texto == null || texto.isBlank()) {
            return "";
        }
        String limpia = Normalizer.normalize(texto.replace('²', '2'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
        if (FORMAS_M2.contains(limpia)) {
            return M2;
        }
        if (FORMAS_FT2.contains(limpia)) {
            return FT2;
        }
        if (FORMAS_DM2.contains(limpia)) {
            return DM2;
        }
        if (FORMAS_KG.contains(limpia)) {
            return KG;
        }
        if (FORMAS_PIEL.contains(limpia)) {
            return PIEL;
        }
        if (FORMAS_MM.contains(limpia)) {
            return MM;
        }
        return limpia.isEmpty() ? "" : OTRA;
    }

    /** Una superficie en m²; vacío si la unidad no es de superficie. */
    public static Optional<Double> superficieAM2(double valor, String unidad) {
        return switch (unidad(unidad)) {
            case M2 -> Optional.of(valor);
            case FT2 -> Optional.of(valor / PIES2_POR_M2);
            case DM2 -> Optional.of(valor / DM2_POR_M2);
            default -> Optional.empty();
        };
    }

    /** Un precio por unidad de superficie, por m²; vacío si no es por superficie (por kilo, por piel). */
    public static Optional<Double> precioPorM2(double precio, String unidadSuperficie) {
        return switch (unidad(unidadSuperficie)) {
            case M2 -> Optional.of(precio);
            case FT2 -> Optional.of(precio * PIES2_POR_M2);
            case DM2 -> Optional.of(precio * DM2_POR_M2);
            default -> Optional.empty();
        };
    }

    /** Si esa moneda es el euro (o no se dijo ninguna distinta). */
    public static boolean esEuro(String moneda) {
        if (moneda == null || moneda.isBlank()) {
            return true;
        }
        String limpia = moneda.trim().toLowerCase(Locale.ROOT);
        return limpia.equals("eur") || limpia.equals("€") || limpia.equals("euro") || limpia.equals("euros");
    }
}
