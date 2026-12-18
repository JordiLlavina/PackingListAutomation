package com.puntotres.packinglist.service.expediciones;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/**
 * Lee el excel de artículos que exporta ICSUITE: una hoja con las columnas
 * {@code CODI} y {@code DENOMINACIO} (unas veinte mil filas).
 *
 * <p>Lo que no se ve en el excel y sí importa:
 * <ul>
 * <li>Los códigos que son solo cifras llegan como número ({@code 20.0}): se
 * escriben como entero, que es como los tiene el ERP.</li>
 * <li>Unos pocos códigos los convirtió Excel en fecha al exportar
 * ({@code 1-5} → 1 de mayo). El código de verdad ya no se puede saber: se
 * saltan y se cuentan, nunca se adivinan.</li>
 * <li>Hay códigos repetidos: manda la última fila, como al pegar una lista
 * encima de otra.</li>
 * </ul>
 */
public final class LectorArticulosExcel {

    static final int MAX_CODIGO = 40;
    static final int MAX_DENOMINACION = 200;
    private static final Set<String> CABECERAS_CODIGO = Set.of("CODI", "CODIGO", "CODIARTICLE", "ARTICLE", "ARTICULO");
    private static final Set<String> CABECERAS_DENOMINACION = Set.of("DENOMINACIO", "DENOMINACION", "DESCRIPCIO",
            "DESCRIPCION");
    private static final int MAX_AVISOS = 20;

    /**
     * @param articulos código → denominación (puede ser vacía), sin repetidos
     * @param fechas    filas saltadas porque Excel convirtió el código en fecha
     * @param repetidos filas cuyo código ya había salido antes
     */
    public record Lectura(Map<String, String> articulos, int fechas, int repetidos, int otrosSaltados,
            List<String> avisos) {
    }

    public Lectura leer(InputStream excel) throws IOException {
        try (Workbook libro = WorkbookFactory.create(excel)) {
            for (Sheet hoja : libro) {
                int[] columnas = buscarCabecera(hoja);
                if (columnas != null) {
                    return leerHoja(hoja, columnas[0], columnas[1], columnas[2]);
                }
            }
        }
        throw new IllegalArgumentException("El excel no tiene ninguna hoja con las columnas CODI y DENOMINACIO");
    }

    private Lectura leerHoja(Sheet hoja, int filaCabecera, int colCodigo, int colDenominacion) {
        Map<String, String> articulos = new LinkedHashMap<>();
        List<String> avisos = new ArrayList<>();
        int fechas = 0;
        int repetidos = 0;
        int otros = 0;
        for (int i = filaCabecera + 1; i <= hoja.getLastRowNum(); i++) {
            Row fila = hoja.getRow(i);
            if (fila == null) {
                continue;
            }
            Cell celda = fila.getCell(colCodigo);
            if (esFecha(celda)) {
                fechas++;
                avisar(avisos, "Fila " + (i + 1) + ": Excel convirtió el código en una fecha y no se puede "
                        + "saber cuál era; se salta (denominación: " + texto(fila.getCell(colDenominacion)) + ")");
                continue;
            }
            String codigo = texto(celda);
            if (codigo.isEmpty()) {
                continue;
            }
            if (codigo.length() > MAX_CODIGO) {
                otros++;
                avisar(avisos, "Fila " + (i + 1) + ": el código «" + codigo + "» es demasiado largo; se salta");
                continue;
            }
            String denominacion = texto(fila.getCell(colDenominacion));
            if (denominacion.length() > MAX_DENOMINACION) {
                denominacion = denominacion.substring(0, MAX_DENOMINACION);
            }
            if (articulos.put(codigo, denominacion) != null) {
                repetidos++;
            }
        }
        return new Lectura(articulos, fechas, repetidos, otros, avisos);
    }

    private static void avisar(List<String> avisos, String aviso) {
        if (avisos.size() < MAX_AVISOS) {
            avisos.add(aviso);
        }
    }

    /** Fila de cabecera, columna del código y de la denominación, en las diez primeras filas. */
    private static int[] buscarCabecera(Sheet hoja) {
        for (int i = hoja.getFirstRowNum(); i <= Math.min(hoja.getLastRowNum(), hoja.getFirstRowNum() + 10); i++) {
            Row fila = hoja.getRow(i);
            if (fila == null) {
                continue;
            }
            int codigo = -1;
            int denominacion = -1;
            for (Cell celda : fila) {
                String clave = clave(texto(celda));
                if (codigo < 0 && CABECERAS_CODIGO.contains(clave)) {
                    codigo = celda.getColumnIndex();
                } else if (denominacion < 0 && CABECERAS_DENOMINACION.contains(clave)) {
                    denominacion = celda.getColumnIndex();
                }
            }
            if (codigo >= 0 && denominacion >= 0) {
                return new int[] { i, codigo, denominacion };
            }
        }
        return null;
    }

    private static boolean esFecha(Cell celda) {
        if (celda == null) {
            return false;
        }
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType()
                : celda.getCellType();
        return tipo == CellType.NUMERIC && DateUtil.isCellDateFormatted(celda);
    }

    /** El texto de la celda; un número entero sin {@code .0}. */
    static String texto(Cell celda) {
        if (celda == null) {
            return "";
        }
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType()
                : celda.getCellType();
        String texto = switch (tipo) {
            case STRING -> celda.getStringCellValue();
            case NUMERIC -> {
                double n = celda.getNumericCellValue();
                yield n == Math.rint(n) && Math.abs(n) < 1e15 ? Long.toString((long) n)
                        : BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
            }
            case BOOLEAN -> Boolean.toString(celda.getBooleanCellValue());
            default -> "";
        };
        return texto.replace('\u00a0', ' ').trim().replaceAll("\\s+", " ");
    }

    private static String clave(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase().replaceAll("[^A-Z]", "");
    }
}
