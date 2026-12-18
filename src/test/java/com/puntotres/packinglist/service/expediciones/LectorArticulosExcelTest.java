package com.puntotres.packinglist.service.expediciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class LectorArticulosExcelTest {

    @Test
    void leeCodigosYDenominacionesConLosCasosRarosDelExcelDeIcsuite() throws Exception {
        LectorArticulosExcel.Lectura lectura = new LectorArticulosExcel()
                .leer(new ByteArrayInputStream(ExcelArticulosDePrueba.generar()));

        assertEquals(List.of("F-PD1507", "R-HLA326", "20", "R-PP00", "QULL027.AL216"),
                List.copyOf(lectura.articulos().keySet()));
        assertEquals("ETIQUETA NUMERO VEINTE", lectura.articulos().get("20"));
        // El repetido: manda la última fila, con los espacios reducidos.
        assertEquals("PAPEL BLANCO ( HOJA )", lectura.articulos().get("R-PP00"));
        assertEquals(1, lectura.repetidos());
        assertEquals(1, lectura.fechas());
        assertTrue(lectura.avisos().get(0).contains("fecha"));
        assertFalse(lectura.articulos().containsKey(""));
    }

    @Test
    void unExcelSinLasColumnasSeRechazaDiciendoCualesFaltan() throws Exception {
        byte[] vacio;
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            libro.createSheet("Hoja1").createRow(0).createCell(0).setCellValue("REFERENCIA");
            libro.write(out);
            vacio = out.toByteArray();
        }
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new LectorArticulosExcel().leer(new ByteArrayInputStream(vacio)));
        assertTrue(e.getMessage().contains("CODI"));
    }
}
