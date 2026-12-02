package com.puntotres.packinglist.service.corte;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;

/**
 * Lee el excel de pedido de SMS de AMI ("AMI x PUNTOTRES LLG SLG SMS et TAP
 * ORDER 13-NOVEMBRE.xlsx"). No es una fila por referencia como el de APC
 * ({@link ApcSmsExcel}) sino una CUADRÍCULA:
 *
 * <ul>
 *   <li><b>Columnas = modelos</b>: por encima de la fila de títulos, una celda
 *       "ULL814" y debajo, en la misma celda, "SAC AMI CANDY" hace de esa columna el modelo ULL814, con su
 *       nombre de bolso. Su croquis es la imagen anclada en esa columna por
 *       encima de los títulos, con el recorte de Excel aplicado. Una columna
 *       sin modelo encima (los totales en rojo) no cuenta.</li>
 *   <li><b>Filas = tejido + color</b>: AMI FABRIC CODE (el tejido, "AL0245",
 *       que con el modelo hace la referencia "ULL814.AL0245"), ARTICLE
 *       REFERENCE (la piel del proveedor, "BARON", decisión del usuario: no la
 *       MATERIAL DESCRIPTION), SUPPLIER COLOR CODE (su color) y AMI COLOR (el
 *       color del bolso, "001 – NOIR"). El tejido y la piel van en celdas
 *       combinadas hacia abajo: se arrastran hasta la siguiente que traiga
 *       otro. Una fila sin AMI COLOR (la de sumas) no se lee.</li>
 *   <li><b>El cruce = las muestras</b>: "1", o "1+1", que es una SMS y un TAP
 *       (test au porter) y se corta la suma (decisión del usuario). Vacía o
 *       0, ese modelo no va en ese color.</li>
 * </ul>
 *
 * Las hojas cuyo nombre lleva TAP no se leen: su TAP ya va en el "+1" de la
 * hoja de SMS (decisión del usuario). Sin forro: el excel no lo trae.
 */
public final class AmiSmsExcel {

    static final String TITULO_TEJIDO = "AMI FABRIC CODE";
    static final String TITULO_COLOR = "AMI COLOR";

    private static final String TEJIDO = ApcSmsExcel.clave(TITULO_TEJIDO);
    private static final String COLOR = ApcSmsExcel.clave(TITULO_COLOR);
    private static final String PIEL = ApcSmsExcel.clave("ARTICLE REFERENCE");
    private static final String COLOR_PIEL = ApcSmsExcel.clave("SUPPLIER COLOR CODE");
    private static final String TAP = "TAP";

    private static final int FILAS_BUSCANDO_TITULOS = 30;
    /**
     * El modelo y su nombre: letras seguidas de cifras ("ULL814", "USL760") y
     * detrás el nombre, en el real tras un salto de línea dentro de la celda
     * ("ULL814⏎SAC AMI CANDY", que {@link ApcSmsExcel#texto} deja con un
     * espacio), o tras una barra ("ULL814 / SAC AMI CANDY").
     */
    private static final Pattern MODELO = Pattern.compile("^([A-Za-z]{2,}\\d[A-Za-z0-9]*)(?:\\s*/?\\s*(.*))?$");
    /** "1", "1+1", "2 + 1". */
    private static final Pattern SUMA = Pattern.compile("^\\d+(\\s*\\+\\s*\\d+)*$");
    /** La raya entre el código y la descripción del color: "001 – NOIR", "A853 - ROUGE ECARLATE". */
    private static final Pattern RAYA = Pattern.compile("^(\\S+)\\s*[-–—]\\s*");

    private record Titulos(int fila, int tejido, int color, int piel, int colorPiel) {
    }

    private record ColumnaModelo(int columna, String modelo, String nombre) {
    }

    private AmiSmsExcel() {
    }

    /**
     * Lanza IllegalArgumentException con un mensaje en español si ninguna hoja
     * (sin contar las de TAP) tiene las columnas del excel de SMS de AMI.
     */
    public static ApcSmsExcel.Lectura leer(byte[] excel, ClienteCorte cliente) throws IOException {
        return ApcSmsExcel.abrir(excel, libro -> leer(libro, cliente));
    }

    private static ApcSmsExcel.Lectura leer(Workbook libro, ClienteCorte cliente) {
        List<LineaSms> lineas = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        Map<String, Optional<Imagen>> imagenes = new HashMap<>();
        boolean algunaHoja = false;
        for (Sheet hoja : libro) {
            String nombre = hoja.getSheetName().trim();
            if (ApcSmsExcel.clave(nombre).contains(TAP)) {
                continue;
            }
            Optional<Titulos> titulos = titulos(hoja);
            if (titulos.isEmpty()) {
                if (ApcSmsExcel.tieneDatos(hoja)) {
                    avisos.add("La hoja " + nombre + " no tiene las columnas del excel de SMS de AMI ("
                            + titulosObligatorios() + "): no se lee");
                }
                continue;
            }
            algunaHoja = true;
            List<ColumnaModelo> modelos = modelos(hoja, titulos.get().fila());
            if (modelos.isEmpty()) {
                avisos.add("La hoja " + nombre + " no tiene ningún modelo encima de los títulos (una celda como "
                        + "«ULL814» con el nombre del bolso debajo): no se lee");
                continue;
            }
            leerHoja(hoja, nombre, titulos.get(), modelos, cliente, imagenes, lineas, avisos);
        }
        if (!algunaHoja) {
            throw new IllegalArgumentException("no tiene ninguna hoja con las columnas " + titulosObligatorios()
                    + ": revisa que sea el excel de pedido de SMS de AMI");
        }
        return new ApcSmsExcel.Lectura(lineas, avisos);
    }

    /** Por modelo (de izquierda a derecha) y, dentro, por fila: las fichas de un bolso van juntas. */
    private static void leerHoja(Sheet hoja, String nombre, Titulos titulos, List<ColumnaModelo> modelos,
                                 ClienteCorte cliente, Map<String, Optional<Imagen>> imagenes,
                                 List<LineaSms> lineas, List<String> avisos) {
        Map<Integer, List<ApcSmsExcel.Croquis>> croquis = croquisPorColumna(hoja, titulos.fila());
        for (ColumnaModelo modelo : modelos) {
            List<Imagen> delModelo = new ArrayList<>();
            for (ApcSmsExcel.Croquis dibujo : croquis.getOrDefault(modelo.columna(), List.of())) {
                ApcSmsExcel.imagen(dibujo, imagenes, nombre + ", modelo " + modelo.modelo(), avisos)
                        .filter(leida -> !delModelo.contains(leida)).ifPresent(delModelo::add);
            }
            String tejido = "";
            String piel = "";
            for (int numero = titulos.fila() + 1; numero <= hoja.getLastRowNum(); numero++) {
                Row fila = hoja.getRow(numero);
                if (fila == null) {
                    continue;
                }
                String tejidoFila = ApcSmsExcel.texto(fila, titulos.tejido()).replaceAll("\\s+", "")
                        .toUpperCase(Locale.ROOT);
                if (!tejidoFila.isEmpty()) {
                    tejido = tejidoFila;
                    piel = ApcSmsExcel.texto(fila, titulos.piel());
                }
                String textoColor = ApcSmsExcel.texto(fila, titulos.color());
                if (textoColor.isEmpty()) {
                    continue;
                }
                String encargo = ApcSmsExcel.texto(fila, modelo.columna());
                int muestras = muestras(encargo);
                if (muestras == 0) {
                    continue;
                }
                String referencia = tejido.isEmpty() ? modelo.modelo() : modelo.modelo() + "." + tejido;
                ColorCorte color = cliente.colorDeProduccion(sinRaya(textoColor).toUpperCase(Locale.ROOT));
                String celda = nombre + ", celda " + new CellReference(numero, modelo.columna()).formatAsString(false);
                if (muestras < 0) {
                    avisos.add(celda + " (" + referencia + " " + color.nombre() + "): dice «" + encargo
                            + "», que no es un número de muestras: no se corta");
                    continue;
                }
                if (tejido.isEmpty()) {
                    avisos.add(celda + " (" + modelo.modelo() + " " + color.nombre() + "): sin «" + TITULO_TEJIDO
                            + "», la referencia sale sin tejido");
                }
                String modeloPartido = cliente.partir(referencia).modelo();
                lineas.add(new LineaSms(nombre, numero + 1, referencia,
                        modeloPartido.isEmpty() ? modelo.modelo() : modeloPartido, modelo.nombre(),
                        color.conBolsos(muestras), "",
                        new PielesArticulo(new PielCorte(piel, ApcSmsExcel.texto(fila, titulos.colorPiel())),
                                new PielCorte("", ""), List.of()),
                        muestras, delModelo));
            }
        }
    }

    /**
     * Las muestras de una celda: la suma de los números ("1+1" = 2, una SMS y
     * un TAP), 0 si está vacía o es 0, y -1 si no se entiende.
     */
    static int muestras(String texto) {
        String limpio = texto == null ? "" : texto.trim();
        if (limpio.isEmpty()) {
            return 0;
        }
        if (!SUMA.matcher(limpio).matches()) {
            return -1;
        }
        int suma = 0;
        for (String parte : limpio.split("\\+")) {
            try {
                suma += Integer.parseInt(parte.trim());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return suma;
    }

    /** "001 – NOIR" → "001 NOIR": la regla de color de AMI no espera la raya. */
    private static String sinRaya(String color) {
        Matcher raya = RAYA.matcher(color);
        return raya.find() ? raya.replaceFirst("$1 ") : color;
    }

    private static Optional<Titulos> titulos(Sheet hoja) {
        int ultima = Math.min(hoja.getLastRowNum(), FILAS_BUSCANDO_TITULOS);
        for (int numero = hoja.getFirstRowNum(); numero <= ultima; numero++) {
            Row fila = hoja.getRow(numero);
            if (fila == null) {
                continue;
            }
            Map<String, Integer> titulos = new HashMap<>();
            for (Cell celda : fila) {
                titulos.putIfAbsent(ApcSmsExcel.clave(ApcSmsExcel.texto(fila, celda.getColumnIndex())),
                        celda.getColumnIndex());
            }
            if (titulos.containsKey(TEJIDO) && titulos.containsKey(COLOR)) {
                return Optional.of(new Titulos(numero, titulos.get(TEJIDO), titulos.get(COLOR),
                        titulos.getOrDefault(PIEL, -1), titulos.getOrDefault(COLOR_PIEL, -1)));
            }
        }
        return Optional.empty();
    }

    /** Las columnas con un "MODELO / NOMBRE" por encima de los títulos, de izquierda a derecha. */
    private static List<ColumnaModelo> modelos(Sheet hoja, int filaTitulos) {
        Map<Integer, ColumnaModelo> porColumna = new LinkedHashMap<>();
        for (int numero = hoja.getFirstRowNum(); numero < filaTitulos; numero++) {
            Row fila = hoja.getRow(numero);
            if (fila == null) {
                continue;
            }
            for (Cell celda : fila) {
                Matcher modelo = MODELO.matcher(ApcSmsExcel.texto(fila, celda.getColumnIndex()));
                if (modelo.matches()) {
                    porColumna.putIfAbsent(celda.getColumnIndex(), new ColumnaModelo(celda.getColumnIndex(),
                            modelo.group(1).toUpperCase(Locale.ROOT),
                            modelo.group(2) == null ? "" : modelo.group(2).trim()));
                }
            }
        }
        return porColumna.values().stream().sorted((a, b) -> Integer.compare(a.columna(), b.columna())).toList();
    }

    /** Columna → las imágenes ancladas en ella por encima de los títulos (el logo de AMI cae en la A). */
    private static Map<Integer, List<ApcSmsExcel.Croquis>> croquisPorColumna(Sheet hoja, int filaTitulos) {
        Map<Integer, List<ApcSmsExcel.Croquis>> porColumna = new HashMap<>();
        if (!(hoja instanceof XSSFSheet xssf) || xssf.getDrawingPatriarch() == null) {
            return porColumna;
        }
        for (XSSFShape forma : xssf.getDrawingPatriarch().getShapes()) {
            if (!(forma instanceof XSSFPicture imagen)
                    || !(imagen.getAnchor() instanceof XSSFClientAnchor ancla)
                    || ancla.getRow1() >= filaTitulos) {
                continue;
            }
            porColumna.computeIfAbsent((int) ancla.getCol1(), columna -> new ArrayList<>())
                    .add(new ApcSmsExcel.Croquis(imagen.getPictureData().getData(), ApcSmsExcel.recorte(imagen)));
        }
        return porColumna;
    }

    private static String titulosObligatorios() {
        return "«" + TITULO_TEJIDO + "» y «" + TITULO_COLOR + "»";
    }
}
