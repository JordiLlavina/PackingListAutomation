package com.puntotres.packinglist.service.expediciones;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Un excel de artículos como el que exporta ICSUITE (hoja «Hoja1», CODI y
 * DENOMINACIO), pequeño y con los casos raros del de verdad: un código
 * numérico, uno que Excel convirtió en fecha y uno repetido. Inventado: el
 * excel real no se sube al repositorio.
 */
public final class ExcelArticulosDePrueba {

    private ExcelArticulosDePrueba() {
    }

    public static byte[] generar() {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Hoja1");
            Row cabecera = hoja.createRow(0);
            cabecera.createCell(0).setCellValue("CODI");
            cabecera.createCell(1).setCellValue("DENOMINACIO");
            fila(hoja, 1, "F-PD1507", "PIQUETE D 18883/15 /LAITON VIBRE");
            fila(hoja, 2, "R-HLA326", "HILO SERAFIL AMANN 5000MTS/Nº40 CREMA");
            Row numerica = hoja.createRow(3);
            numerica.createCell(0).setCellValue(20.0);
            numerica.createCell(1).setCellValue("ETIQUETA NUMERO VEINTE");
            Row fecha = hoja.createRow(4);
            CellStyle estiloFecha = libro.createCellStyle();
            estiloFecha.setDataFormat(libro.getCreationHelper().createDataFormat().getFormat("d-mmm"));
            fecha.createCell(0).setCellValue(LocalDate.of(2026, 5, 1));
            fecha.getCell(0).setCellStyle(estiloFecha);
            fecha.createCell(1).setCellValue("ARTICULO CONVERTIDO EN FECHA");
            fila(hoja, 5, "R-PP00", "PAPEL BLANCO (HOJA) viejo");
            fila(hoja, 6, "R-PP00", "PAPEL BLANCO  ( HOJA )");
            fila(hoja, 7, "QULL027.AL216", "PIEL CON CÓDIGO LARGO");
            fila(hoja, 8, "", "fila sin código");
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void fila(Sheet hoja, int i, String codigo, String denominacion) {
        Row fila = hoja.createRow(i);
        fila.createCell(0).setCellValue(codigo);
        fila.createCell(1).setCellValue(denominacion);
    }
}
