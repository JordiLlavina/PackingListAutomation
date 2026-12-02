package com.puntotres.packinglist.service.corte;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.function.Consumer;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.testutil.FotosDePrueba;

/**
 * El lector del excel de SMS de AMI, contra la copia del real de AH27 (sin
 * los croquis: en el repo no entra ninguna imagen real) y, para los croquis y
 * los casos raros, contra libros hechos aquí.
 */
class AmiSmsExcelTest {

    private final ClienteCorte ami = new AmiCorte();

    private static byte[] real() throws IOException {
        try (InputStream entrada = AmiSmsExcelTest.class.getResourceAsStream("/ejemplos/corte/SMS_AMI_AH27.xlsx")) {
            return entrada.readAllBytes();
        }
    }

    @Test
    void leeElRealSinLasColumnasDeTotales() throws IOException {
        ApcSmsExcel.Lectura lectura = AmiSmsExcel.leer(real(), ami);

        // 4 modelos (G, H, I, K) × 3 colores; las columnas J y L son totales, sin modelo encima.
        assertEquals(12, lectura.lineas().size(), lectura.lineas().toString());
        // «1+1» es una SMS y un TAP: se cortan las dos. Cuadra con los totales en rojo (10 LLG + 4 SLG).
        assertEquals(14, lectura.lineas().stream().mapToInt(LineaSms::muestras).sum());
        assertEquals(List.of("ULL814", "ULL815", "ULL820", "USL760"),
                lectura.lineas().stream().map(LineaSms::modelo).distinct().toList(), "por modelo, de izquierda a derecha");

        LineaSms primera = lectura.lineas().get(0);
        assertEquals("ULL814.AL0245", primera.referencia());
        assertEquals("SAC AMI CANDY", primera.nombreModelo());
        assertEquals("001", primera.color().codigo());
        assertEquals("NOIR", primera.color().descripcion(), "sin la raya de «001 – NOIR»");
        assertEquals(2, primera.muestras());
        assertEquals("BARON", primera.pieles().principal().nombre(), "la ARTICLE REFERENCE, no la descripción");
        assertEquals("NOIR FW27", primera.pieles().principal().color());
        assertEquals("", primera.pieles().forro().nombre());
        assertEquals("PUNTOTRES SMS, fila 8", primera.donde(), "el nombre de la hoja sin el espacio del final");

        LineaSms rosa = lectura.lineas().get(2);
        assertEquals("A868", rosa.color().codigo());
        assertEquals("ROSE PALE", rosa.color().descripcion());
        assertEquals("USL760.AL0245", lectura.lineas().get(9).referencia());
        assertEquals("PORTEFEUILLE PLIE AMI CANDY", lectura.lineas().get(9).nombreModelo());
        assertEquals(List.of(), lectura.avisos());
    }

    @Test
    void laHojaTapNoSeLeePorqueYaVaEnElMasUnoDeLaDeSms() throws IOException {
        ApcSmsExcel.Lectura lectura = AmiSmsExcel.leer(real(), ami);

        assertTrue(lectura.lineas().stream().allMatch(linea -> linea.hoja().equals("PUNTOTRES SMS")));
        assertTrue(lectura.avisos().stream().noneMatch(aviso -> aviso.contains("TAP")), lectura.avisos().toString());
    }

    @Test
    void elTejidoYLaPielSeArrastranHaciaAbajo() throws IOException {
        byte[] excel = libro(hoja -> {
            datos(hoja, 4, "AL9001", "NAPA", "0014 – ROUGE", "2");
            datos(hoja, 5, "", "", "A237 - VERT", "1");
            datos(hoja, 6, "al 9002", "BARON", "001 NOIR", "3");
        });

        List<LineaSms> lineas = AmiSmsExcel.leer(excel, ami).lineas();

        assertEquals(List.of("ULL900.AL9001", "ULL900.AL9001", "ULL900.AL9002"),
                lineas.stream().map(LineaSms::referencia).toList());
        assertEquals(List.of("NAPA", "NAPA", "BARON"),
                lineas.stream().map(linea -> linea.pieles().principal().nombre()).toList());
        assertEquals(List.of("0014 ROUGE", "A237 VERT", "001 NOIR"),
                lineas.stream().map(linea -> linea.color().nombre()).toList());
    }

    @Test
    void elModeloValeConBarraOConElNombreDebajo() throws IOException {
        byte[] excel = libro(hoja -> {
            datos(hoja, 4, "AL9001", "NAPA", "0014 ROUGE", "2");
            hoja.getRow(4).createCell(7).setCellValue("1");
        });

        List<LineaSms> lineas = AmiSmsExcel.leer(excel, ami).lineas();

        assertEquals(List.of("ULL900.AL9001", "ULL901.AL9001"), lineas.stream().map(LineaSms::referencia).toList());
        assertEquals(List.of("BOLSO PRUEBA", "OTRO BOLSO"), lineas.stream().map(LineaSms::nombreModelo).toList());
    }

    @Test
    void elCroquisEsLaImagenDeLaColumnaDelModelo() throws IOException {
        byte[] croquis = FotosDePrueba.jpeg(300, 200, Color.RED);
        byte[] logo = FotosDePrueba.jpeg(50, 50, Color.BLUE);
        byte[] excel = libro(hoja -> {
            datos(hoja, 4, "AL9001", "NAPA", "0014 ROUGE", "2");
            XSSFDrawing dibujo = hoja.createDrawingPatriarch();
            imagenEn(dibujo, hoja.getWorkbook().addPicture(croquis, Workbook.PICTURE_TYPE_JPEG), 0, 6);
            // El logo de AMI, arriba a la izquierda, no es de ningún modelo.
            imagenEn(dibujo, hoja.getWorkbook().addPicture(logo, Workbook.PICTURE_TYPE_JPEG), 0, 0);
        });

        LineaSms linea = AmiSmsExcel.leer(excel, ami).lineas().get(0);

        assertEquals(1, linea.croquis().size());
        assertEquals(300, linea.croquis().get(0).ancho());
    }

    @Test
    void unaCantidadQueNoSeEntiendeSeAvisaYNoSeCorta() throws IOException {
        byte[] excel = libro(hoja -> {
            datos(hoja, 4, "AL9001", "NAPA", "0014 ROUGE", "?");
            datos(hoja, 5, "", "", "A237 VERT", "0");
            datos(hoja, 6, "", "", "001 NOIR", "1 + 2");
        });

        ApcSmsExcel.Lectura lectura = AmiSmsExcel.leer(excel, ami);

        assertEquals(1, lectura.lineas().size());
        assertEquals(3, lectura.lineas().get(0).muestras());
        assertEquals(List.of("SMS, celda G5 (ULL900.AL9001 0014 ROUGE): dice «?», que no es un número de "
                + "muestras: no se corta"), lectura.avisos());
    }

    @Test
    void lasMuestrasSonLaSumaDeLoQueVaConMas() {
        assertEquals(2, AmiSmsExcel.muestras("1+1"));
        assertEquals(3, AmiSmsExcel.muestras(" 2 + 1 "));
        assertEquals(1, AmiSmsExcel.muestras("1"));
        assertEquals(0, AmiSmsExcel.muestras(""));
        assertEquals(0, AmiSmsExcel.muestras("0"));
        assertEquals(-1, AmiSmsExcel.muestras("TBC"));
    }

    @Test
    void unExcelSinLosTitulosSeRechaza() throws IOException {
        byte[] apc;
        try (InputStream entrada = getClass().getResourceAsStream("/ejemplos/corte/COMMANDE_SMS_APC_FALL27.xlsx")) {
            apc = entrada.readAllBytes();
        }

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> AmiSmsExcel.leer(apc, ami));
        assertTrue(error.getMessage().contains("«AMI FABRIC CODE»"), error.getMessage());
    }

    // --- Un libro como el de AMI: modelo en la fila 2, títulos en la 4, datos desde la 5 ---

    private static byte[] libro(Consumer<XSSFSheet> rellenar) throws IOException {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            XSSFSheet hoja = libro.createSheet("SMS");
            hoja.createRow(1).createCell(6).setCellValue("ULL900 / BOLSO PRUEBA");
            // Como en el real: el código y, en la misma celda tras un salto de línea, el nombre.
            hoja.getRow(1).createCell(7).setCellValue("ULL901\nOTRO BOLSO");
            hoja.createRow(2).createCell(6).setCellValue("MADE IN MOROCCO");
            Row titulos = hoja.createRow(3);
            String[] textos = {"AMI FABRIC CODE", "MATERIAL DESCRIPTION", "ARTICLE REFERENCE", "SUPPLIER",
                    "SUPPLIER COLOR CODE", "AMI COLOR", "SMS LANCÉS"};
            for (int i = 0; i < textos.length; i++) {
                titulos.createCell(i).setCellValue(textos[i]);
            }
            rellenar.accept(hoja);
            // El tejido va combinado hacia abajo, como en el real.
            if (hoja.getRow(5) != null && hoja.getRow(5).getCell(0) == null) {
                hoja.addMergedRegion(new CellRangeAddress(4, 5, 0, 0));
            }
            libro.write(salida);
            return salida.toByteArray();
        }
    }

    private static void datos(XSSFSheet hoja, int fila, String tejido, String piel, String color, String muestras) {
        Row nueva = hoja.createRow(fila);
        if (!tejido.isEmpty()) {
            nueva.createCell(0).setCellValue(tejido);
            nueva.createCell(1).setCellValue("CUIR");
            nueva.createCell(2).setCellValue(piel);
        }
        nueva.createCell(4).setCellValue(color + " FW27");
        nueva.createCell(5).setCellValue(color);
        nueva.createCell(6).setCellValue(muestras);
    }

    private static void imagenEn(XSSFDrawing dibujo, int indice, int fila, int columna) {
        XSSFClientAnchor ancla = new XSSFClientAnchor(0, 0, 0, 0, columna, fila, columna + 1, fila + 1);
        dibujo.createPicture(ancla, indice);
    }
}
