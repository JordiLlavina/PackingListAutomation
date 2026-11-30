package com.puntotres.packinglist.service.etiquetas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.util.AreaReference;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.service.etiquetas.AmiEtiquetasExcelBuilder.EtiquetaCaja;

class AmiEtiquetasExcelBuilderTest {

    private final AmiEtiquetasExcelBuilder builder = new AmiEtiquetasExcelBuilder();

    private static final String EAN13_BOLSO = "3666598354771";
    private static final String EAN128_BOLSO =
            "366659835477100001000077030000000000000000MA";
    private static final EtiquetaArticulo ARTICULO_BOLSO = new EtiquetaArticulo(
            "ULL163.AL0052", "Size: U", "221 BLACK", "Cde: 07703", EAN13_BOLSO);

    private static final EtiquetaArticulo ARTICULO = new EtiquetaArticulo(
            "ULL163.AL0052", "Size: U", "221 DARK COFFEE", "Cde: 07703", "3666598354771");

    private static EtiquetaCaja etiquetaBolso(String parcel) {
        return new EtiquetaCaja("H26", "ULL163.AL0052", "221 BLACK",
                "U", "50", "5,28 KGS", parcel, "07703", EAN128_BOLSO, ARTICULO_BOLSO);
    }

    private static XSSFWorkbook generar(AmiEtiquetaLayout layout) throws IOException {
        AmiEtiquetasExcelBuilder builder = new AmiEtiquetasExcelBuilder();
        byte[] contenido = builder.generar(layout, List.of(new AmiEtiquetasExcelBuilder
                .EtiquetaCaja("H26", "ULL163.AL0052", "221", "U", "5", "5,28 KGS",
                        "1 / 1", "07703", "366659835477100001000077030000000000000000ES",
                        ARTICULO)));
        return new XSSFWorkbook(new ByteArrayInputStream(contenido));
    }

    private static XSSFWorkbook generarUnaEtiquetaFrance() throws IOException {
        return generar(AmiEtiquetaLayout.FRANCE);
    }

    private static XSSFWorkbook generarUnaEtiquetaJapan() throws IOException {
        return generar(AmiEtiquetaLayout.JAPAN);
    }

    @Test
    void generaUnaHojaSoloConLaDestinacionPedida() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA, List.of(etiquetaBolso("1 / 1")));
        try (XSSFWorkbook libro = abrir(excel)) {
            assertEquals(1, libro.getNumberOfSheets());
            assertEquals("AMI CHINA", libro.getSheetName(0));
        }
    }

    @Test
    void escribeLosValoresEnLasDosEtiquetasDelPar() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA, List.of(etiquetaBolso("1 / 1")));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            AmiEtiquetaLayout layout = AmiEtiquetaLayout.CHINA;
            // Etiqueta 1 (bloque 0). El order number pisa el valor de
            // ejemplo que trae la plantilla.
            assertEquals("07703", texto(hoja, layout.filaOrderNumber(), 2));
            assertEquals("H26", texto(hoja, layout.filaTemporada(), 1));
            assertEquals("ULL163.AL0052", texto(hoja, layout.filaReferencia(), 2));
            assertEquals("221 BLACK", texto(hoja, layout.filaColor(), 2));
            assertEquals("U", texto(hoja, layout.filaTalla(), 2));
            assertEquals("50", texto(hoja, layout.filaCantidad(), 2));
            assertEquals("5,28 KGS", texto(hoja, layout.filaPeso(), 2));
            assertEquals("1 / 1", texto(hoja, layout.filaParcel(), 2));
            // Etiqueta 2 = mismas celdas + offsetSegundaEtiqueta
            int offset = layout.offsetSegundaEtiqueta();
            assertEquals("07703", texto(hoja, layout.filaOrderNumber() + offset, 2));
            assertEquals("ULL163.AL0052", texto(hoja, layout.filaReferencia() + offset, 2));
            assertEquals("1 / 1", texto(hoja, layout.filaParcel() + offset, 2));
        }
    }

    @Test
    void replicaElBloqueParaCadaCajaYSeparaLasPaginas() throws IOException {
        AmiEtiquetaLayout layout = AmiEtiquetaLayout.FRANCE;
        byte[] excel = builder.generar(layout, List.of(
                new EtiquetaCaja("H26", "UBL029.AL0216", "001 BLACK", "85-95",
                        "4-85,33-95", "9,93 KGS", "1 / 2", "07672",
                        EAN128_BOLSO, ARTICULO_BOLSO),
                new EtiquetaCaja("H26", "UBL029.AL0216", "001 BLACK", "105",
                        "3-105", null, "2 / 2", "07672",
                        EAN128_BOLSO, ARTICULO_BOLSO)));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            // Caja 1, etiqueta 1 (FRANCE: bloque de 32 filas).
            assertEquals("85-95", texto(hoja, layout.filaTalla(), 2));
            assertEquals("4-85,33-95", texto(hoja, layout.filaCantidad(), 2));
            // Caja 2 = bloque desplazado 32 filas; peso null = celda en blanco.
            // El order number también se escribe en los bloques copiados.
            int b = layout.alturaBloque();
            assertEquals("07672", texto(hoja, layout.filaOrderNumber() + b, 2));
            assertEquals("UBL029.AL0216", texto(hoja, layout.filaReferencia() + b, 2));
            assertEquals("3-105", texto(hoja, layout.filaCantidad() + b, 2));
            assertEquals("", texto(hoja, layout.filaPeso() + b, 2));
            assertEquals("2 / 2", texto(hoja, layout.filaParcel() + b, 2));
            // Salto de página entre las dos cajas (cada par en su A4).
            assertTrue(hoja.getRowBreaks().length >= 1);
            assertEquals(b - 1, hoja.getRowBreaks()[0]);
            // Los estilos/altos del bloque copiado se conservan (fila de
            // cabecera de la 2ª caja con el alto de la plantilla).
            assertEquals(hoja.getRow(2).getHeightInPoints(),
                    hoja.getRow(2 + b).getHeightInPoints(), 0.01);
        }
    }

    @Test
    void insertaLaImagenCompuestaYElEan128PorEtiquetaYNingunaImagenDeEjemplo() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA, List.of(
                etiquetaBolso("1 / 2"), etiquetaBolso("2 / 2")));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            XSSFDrawing dibujo = hoja.getDrawingPatriarch();
            assertNotNull(dibujo);
            // 2 cajas x 2 etiquetas x 2 imágenes (compuesta + EAN128) = 8, y
            // nada más (las imágenes de ejemplo de la plantilla se limpian).
            assertEquals(8, dibujo.getShapes().size());
        }
    }

    @Test
    void cadaImagenSeAnclaEnLaFilaQueDiceElLayout() throws IOException {
        AmiEtiquetaLayout layout = AmiEtiquetaLayout.CHINA;
        byte[] excel = builder.generar(layout, List.of(etiquetaBolso("1 / 1")));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFDrawing dibujo = libro.getSheetAt(0).getDrawingPatriarch();
            List<Integer> filas = dibujo.getShapes().stream()
                    .map(forma -> ((XSSFPicture) forma).getClientAnchor().getRow1())
                    .sorted()
                    .toList();
            // Las dos filas del layout de CHINA (imagen compuesta y EAN128) y
            // las mismas + offsetSegundaEtiqueta para la etiqueta de abajo.
            int offset = layout.offsetSegundaEtiqueta();
            List<Integer> esperadas = List.of(
                    layout.imagenArticulo().fila(), layout.ean128().fila(),
                    layout.imagenArticulo().fila() + offset, layout.ean128().fila() + offset)
                    .stream().sorted().toList();
            assertEquals(esperadas, filas);
        }
    }

    @Test
    void laTemporadaConservaElEstiloRojoDeLaPlantilla() throws IOException {
        // En la plantilla de AMI FRANCE la celda de temporada va en rojo y
        // así la quiere el cliente: el builder no debe alterar su estilo.
        AmiEtiquetaLayout layout = AmiEtiquetaLayout.FRANCE;
        byte[] excel = builder.generar(layout, List.of(
                new EtiquetaCaja("H26", "UBL029.AL0216", "001 BLACK", "85",
                        "4", "9,93 KGS", "1 / 1", "07672", EAN128_BOLSO, ARTICULO_BOLSO)));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            for (int fila : new int[] {
                    layout.filaTemporada(), layout.filaTemporada() + layout.offsetSegundaEtiqueta() }) {
                var fuente = hoja.getRow(fila).getCell(1).getCellStyle().getFont();
                boolean roja = fuente.getXSSFColor() != null
                        && "FFFF0000".equals(fuente.getXSSFColor().getARGBHex());
                assertTrue(roja, "La temporada de la fila " + fila + " ya no está en rojo");
            }
        }
    }

    @Test
    void enJapanCadaParLlevaAdemasLaDireccionComoImagen() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.JAPAN, List.of(
                etiquetaBolso("1 / 2"), etiquetaBolso("2 / 2")));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            // 2 cajas x 2 etiquetas x (2 imágenes + 1 dirección) = 12 imágenes.
            assertEquals(12, hoja.getDrawingPatriarch().getShapes().size());
        }
    }

    @Test
    void sinEan128SoloSaleLaImagenCompuesta() throws IOException {
        // El Code 128 del PO ya no existe en la plantilla: sin EAN128, lo
        // único que puede dibujarse es la imagen compuesta del artículo.
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA, List.of(
                new EtiquetaCaja("H26", "ULL163.AL0052", "221 BLACK", "U", "50",
                        "5,28 KGS", "1 / 1", "07703", null, ARTICULO_BOLSO)));
        try (XSSFWorkbook libro = abrir(excel)) {
            // Solo la imagen compuesta, en las dos etiquetas del par.
            assertEquals(2, libro.getSheetAt(0).getDrawingPatriarch().getShapes().size());
        }
    }

    @Test
    void unEan13InvalidoDentroDelArticuloNoRompeElExcel() throws IOException {
        // ImagenEtiquetaArticulo ya filtra el EAN13 inválido puertas adentro
        // (la imagen sale sin el código de barras); el builder no debe
        // reventar ni dejar de insertar la imagen compuesta.
        EtiquetaArticulo articuloConEanInvalido = new EtiquetaArticulo(
                "ULL163.AL0052", "Size: U", "221 BLACK", "Cde: 07703", "123");
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA, List.of(
                new EtiquetaCaja("H26", "ULL163.AL0052", "221 BLACK", "U", "50",
                        "5,28 KGS", "1 / 1", "07703", EAN128_BOLSO, articuloConEanInvalido)));
        try (XSSFWorkbook libro = abrir(excel)) {
            // Imagen compuesta + EAN128 en las dos etiquetas = 4.
            assertEquals(4, libro.getSheetAt(0).getDrawingPatriarch().getShapes().size());
        }
    }

    @Test
    void elMismoCodigoNoSeGuardaDosVecesEnElLibro() throws IOException {
        // 3 cajas iguales = 12 imágenes ancladas, pero el .xlsx no debe
        // guardar el PNG de cada imagen más de una vez. Se compara contra una
        // sola caja en vez de contra un número fijo porque el libro arrastra
        // además las imágenes de ejemplo de la plantilla (solo se les quita
        // el anclaje, la parte de imagen se queda).
        byte[] unaCaja = builder.generar(AmiEtiquetaLayout.CHINA,
                List.of(etiquetaBolso("1 / 1")));
        byte[] tresCajas = builder.generar(AmiEtiquetaLayout.CHINA, List.of(
                etiquetaBolso("1 / 3"), etiquetaBolso("2 / 3"), etiquetaBolso("3 / 3")));
        try (XSSFWorkbook conUna = abrir(unaCaja); XSSFWorkbook conTres = abrir(tresCajas)) {
            assertEquals(4, conUna.getSheetAt(0).getDrawingPatriarch().getShapes().size());
            assertEquals(12, conTres.getSheetAt(0).getDrawingPatriarch().getShapes().size());
            assertEquals(conUna.getAllPictures().size(), conTres.getAllPictures().size(),
                    "tres cajas iguales han guardado más PNGs que una: falta la caché");
        }
    }

    @Test
    void sinOrderNumberNoHayImagenesPeroElExcelSaleIgual() throws IOException {
        AmiEtiquetaLayout layout = AmiEtiquetaLayout.CHINA;
        byte[] excel = builder.generar(layout, List.of(
                new EtiquetaCaja("H26", "ULL163.AL0052", null, "U", "50",
                        null, "1 / 1", null, null, null)));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            assertEquals("ULL163.AL0052", texto(hoja, layout.filaReferencia(), 2));
            // Sin order number la celda queda en blanco (el 7703 de ejemplo
            // de la plantilla no debe sobrevivir).
            assertEquals("", texto(hoja, layout.filaOrderNumber(), 2));
            XSSFDrawing dibujo = hoja.getDrawingPatriarch();
            assertTrue(dibujo == null || dibujo.getShapes().isEmpty());
        }
        // Copia para inspección manual, como hace el e2e de packing lists.
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "etiquetas-ami-china-sin-barcode.xlsx"), excel);
    }

    @Test
    void sinFilasExtraElLibroSoloTieneLaHojaDeEtiquetas() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA,
                List.of(etiquetaBolso("1 / 1")), List.of());

        try (XSSFWorkbook libro = abrir(excel)) {
            assertEquals(1, libro.getNumberOfSheets());
        }
    }

    @Test
    void conFilasExtraElLibroAnadeLaHojaDeCodigosDeBarras() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA,
                List.of(etiquetaBolso("1 / 1")),
                List.of(new FilaCodigoBarrasExtra("1 / 1", "CHINA",
                        new EtiquetaArticulo("ULL753.AL0168", "Size: U", "001 IVORY",
                                "Cde: 07665", "3666598313495"),
                        null)));

        try (XSSFWorkbook libro = abrir(excel)) {
            assertEquals(2, libro.getNumberOfSheets());
            assertEquals("AMI CHINA", libro.getSheetName(0));
            assertEquals(HojaCodigosBarrasExtra.NOMBRE_HOJA, libro.getSheetName(1));
        }
    }

    @Test
    void elAreaDeImpresionDeFranceCubreTodasLasCajasEscritas() throws IOException {
        // Finding 1: la plantilla nueva trae Print_Area = $A$1:$D$32 (justo
        // la primera caja) solo en FRANCE; sin estirarla, un envío de más de
        // una caja "parece" completo pero imprime solo la primera. 3 cajas x
        // 32 filas/bloque -> el área tiene que llegar hasta la fila 96.
        AmiEtiquetaLayout layout = AmiEtiquetaLayout.FRANCE;
        byte[] excel = builder.generar(layout, List.of(
                etiquetaBolso("1 / 3"), etiquetaBolso("2 / 3"), etiquetaBolso("3 / 3")));
        try (XSSFWorkbook libro = abrir(excel)) {
            String area = libro.getPrintArea(0);
            assertNotNull(area, "FRANCE debe conservar su área de impresión");
            AreaReference referencia = new AreaReference(area, SpreadsheetVersion.EXCEL2007);
            assertEquals(0, referencia.getFirstCell().getRow());
            assertEquals(3 * layout.alturaBloque() - 1, referencia.getLastCell().getRow());
        }
    }

    @Test
    void elAreaDeImpresionNoExisteEnChina() throws IOException {
        // CHINA no trae Print_Area en la plantilla del cliente: el builder no
        // debe inventarle una.
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA, List.of(
                etiquetaBolso("1 / 2"), etiquetaBolso("2 / 2")));
        try (XSSFWorkbook libro = abrir(excel)) {
            assertNull(libro.getPrintArea(0));
        }
    }

    @Test
    void unDestinoSinCajasNoRompeElAreaDeImpresion() throws IOException {
        // Un destino sin cajas es mal input que un humano puede corregir, no
        // una razón para reventar. Con una lista vacía, FRANCE conserva su área
        // de impresión original intacta y el libro es abrible (por poco que sea).
        byte[] excel = builder.generar(AmiEtiquetaLayout.FRANCE, List.of());
        try (XSSFWorkbook libro = abrir(excel)) {
            // La plantilla de FRANCE tiene Print_Area = $A$1:$D$32 (la primera
            // caja); sin etiquetas escritas se deja igual, no debe reventar al
            // intentar estirarlo a la fila -1.
            String area = libro.getPrintArea(0);
            assertNotNull(area, "FRANCE debe conservar su área de impresión incluso sin etiquetas");
        }
    }

    @Test
    void yaNoHayCodigoDeBarrasDelPo() throws Exception {
        // Antes había 3 imágenes por etiqueta (PO, EAN13, EAN128) y ahora 2
        // (imagen compuesta y EAN128), duplicadas por el par de etiquetas.
        XSSFWorkbook libro = generarUnaEtiquetaFrance();
        assertEquals(4, libro.getSheetAt(0).getDrawingPatriarch().getShapes().size());
    }

    @Test
    void laImagenCompuestaSeAnclaEnElHuecoDeLaPlantilla() throws Exception {
        XSSFWorkbook libro = generarUnaEtiquetaFrance();
        AnclajeBloque hueco = AmiEtiquetaLayout.FRANCE.imagenArticulo();
        // getClientAnchor() y no getPreferredSize(): esta última intenta
        // reescalar a un anclaje de dos celdas y revienta con NPE en las
        // imágenes que el builder ancla con tamaño fijo (una sola celda).
        boolean encontrada = libro.getSheetAt(0).getDrawingPatriarch().getShapes().stream()
                .filter(XSSFPicture.class::isInstance)
                .map(forma -> ((XSSFPicture) forma).getClientAnchor().getFrom())
                .anyMatch(desde -> desde.getRow() == hueco.fila()
                        && ((Number) desde.getColOff()).longValue() == hueco.dx());
        assertTrue(encontrada, "no hay ninguna imagen anclada en el hueco de la plantilla");
    }

    @Test
    void japanConservaSuImagenDeDireccion() throws Exception {
        // La plantilla nueva tiene dos PNG: el mock de la imagen compuesta y
        // la dirección. Si se coge "el primer PNG del libro" sale el mock.
        XSSFWorkbook libro = generarUnaEtiquetaJapan();
        AnclajeBloque direccion = AmiEtiquetaLayout.JAPAN_DIRECCION;
        boolean encontrada = libro.getSheetAt(0).getDrawingPatriarch().getShapes().stream()
                .filter(XSSFPicture.class::isInstance)
                .map(XSSFPicture.class::cast)
                .anyMatch(imagen -> imagen.getClientAnchor().getFrom().getRow()
                                == direccion.fila()
                        && imagen.getPictureData().getData().length > 10_000);
        assertTrue(encontrada, "la dirección de JAPAN no está o es la imagen equivocada");
    }

    @Test
    void elOrderNumberYLaReferenciaCaenEnLasFilasNuevas() throws Exception {
        XSSFWorkbook libro = generarUnaEtiquetaFrance();
        XSSFSheet hoja = libro.getSheetAt(0);
        assertEquals("07703",
                hoja.getRow(AmiEtiquetaLayout.FRANCE.filaOrderNumber()).getCell(2)
                        .getStringCellValue());
        assertEquals("ULL163.AL0052",
                hoja.getRow(AmiEtiquetaLayout.FRANCE.filaReferencia()).getCell(2)
                        .getStringCellValue());
    }

    /** EAN128 bien formado: EAN13 + 00001 + PO a 8 dígitos + 16 ceros + país. */
    private static String ean128(String ean13, int po) {
        return ean13 + "00001" + String.format("%08d", po) + "0000000000000000" + "ES";
    }

    private static EtiquetaArticulo articulo(String referencia, String color, String ean13) {
        return new EtiquetaArticulo(referencia, "Size: U", color, "Cde: 07665", ean13);
    }

    @Test
    void dejaUnExcelEnTargetParaInspeccionManual() throws Exception {
        // No afirma casi nada: existe para abrirlo en Excel, imprimirlo y
        // pasarle un lector de códigos de barras. Es lo único que ningún test
        // puede comprobar.
        var etiqueta = new AmiEtiquetasExcelBuilder.EtiquetaCaja(
                "H26",
                "ULL163.AL0052 / ULL753.AL0168 / UBL029.AL0216",
                "221 / 001 / 001", "U", "5 / 3 / 4", "5,28 KGS", "1 / 1", "07665",
                ean128("3666598354771", 7665),
                articulo("ULL163.AL0052", "221 BLACK", "3666598354771"));
        var extras = List.of(
                new FilaCodigoBarrasExtra("1 / 1", "PARIS",
                        articulo("ULL753.AL0168", "001 IVORY", "3666598313495"),
                        ean128("3666598313495", 7665)),
                new FilaCodigoBarrasExtra("1 / 1", "PARIS",
                        articulo("UBL029.AL0216", "001 BLACK", "3666598890064"),
                        ean128("3666598890064", 7665)));
        byte[] contenido = new AmiEtiquetasExcelBuilder()
                .generar(AmiEtiquetaLayout.FRANCE, List.of(etiqueta), extras);
        Path muestra = Path.of("target/Etiquetas_AMI_PARIS_IMAGEN-COMPUESTA.xlsx");
        Files.write(muestra, contenido);
        // Lo único afirmable de un artefacto cuyo juez es el ojo y el lector
        // de códigos: que el libro se ha escrito y se puede volver a abrir con
        // sus dos hojas.
        try (XSSFWorkbook libro = new XSSFWorkbook(Files.newInputStream(muestra))) {
            assertEquals(2, libro.getNumberOfSheets());
            assertNotNull(libro.getSheet(HojaCodigosBarrasExtra.NOMBRE_HOJA));
        }
    }

    // --- hoja de etiquetas de palet ---

    private static final AmiEtiquetasExcelBuilder.EtiquetaPaletAmi PALET_1 =
            new AmiEtiquetasExcelBuilder.EtiquetaPaletAmi(1, "Nº 1 à Nº 12", "64,58 Kg");
    private static final AmiEtiquetasExcelBuilder.EtiquetaPaletAmi PALET_2 =
            new AmiEtiquetasExcelBuilder.EtiquetaPaletAmi(2, "Nº 13 à Nº 20", "41,20 Kg");
    private static final AmiEtiquetasExcelBuilder.EtiquetaPaletAmi PALET_3 =
            new AmiEtiquetasExcelBuilder.EtiquetaPaletAmi(3, "Nº 21 à Nº 21", null);

    private byte[] conPalets(AmiEtiquetaLayout layout,
                             List<AmiEtiquetasExcelBuilder.EtiquetaPaletAmi> palets)
            throws IOException {
        return builder.generar(layout, List.of(etiquetaBolso("1 / 1")), List.of(), palets);
    }

    @Test
    void conPaletsElLibroAnadeLaHojaDeEtiquetasDePalet() throws IOException {
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA, List.of(PALET_1));
        try (XSSFWorkbook libro = abrir(excel)) {
            assertEquals(2, libro.getNumberOfSheets());
            assertEquals("AMI CHINA", libro.getSheetName(0));
            assertEquals(AmiEtiquetaLayout.CHINA.nombreHojaPalets(), libro.getSheetName(1));
        }
    }

    @Test
    void sinPaletsElLibroNoTraeLaHojaDeEtiquetasDePalet() throws IOException {
        // El campo palet es opcional: si el generador no ha podido componer
        // las etiquetas, esa hoja no debe salir a medias ni en blanco.
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA, List.of());
        try (XSSFWorkbook libro = abrir(excel)) {
            assertEquals(1, libro.getNumberOfSheets());
            assertEquals("AMI CHINA", libro.getSheetName(0));
        }
    }

    /**
     * La plantilla del cliente guarda firstSheet="1" (la primera pestaña
     * visible es la segunda). Con la hoja de palets fuera queda una sola hoja
     * y ese índice apunta a una que no existe: Excel da el libro por
     * corrupto, no lo abre por COM y al repararlo descarta el dibujo
     * («Parte quitada: /xl/drawings/drawing1.xml»), o sea todas las imágenes.
     * Pasaba en cada destinación que iba sin palets (palet 0). Se comprobó
     * abriendo los dos libros con Excel: con la hoja de palets, el mismo
     * dibujo abre bien.
     */
    @Test
    void laPrimeraPestanaVisibleExisteAunqueSeQuiteLaHojaDePalets() throws IOException {
        for (AmiEtiquetaLayout layout : List.of(AmiEtiquetaLayout.CHINA, AmiEtiquetaLayout.JAPAN,
                AmiEtiquetaLayout.FRANCE)) {
            for (var palets : List.of(List.<AmiEtiquetasExcelBuilder.EtiquetaPaletAmi>of(), List.of(PALET_1))) {
                try (XSSFWorkbook libro = abrir(conPalets(layout, palets))) {
                    assertEquals(0, libro.getFirstVisibleTab(),
                            layout.nombreHoja() + " con " + palets.size() + " palets");
                    assertEquals(0, libro.getActiveSheetIndex());
                }
            }
        }
    }

    @Test
    void escribeElRangoDeCajasYElPesoDeCadaPalet() throws IOException {
        byte[] excel = conPalets(AmiEtiquetaLayout.JAPAN, List.of(PALET_1, PALET_2, PALET_3));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheet(AmiEtiquetaLayout.JAPAN.nombreHojaPalets());
            int altura = AmiEtiquetaLayout.ALTURA_BLOQUE_PALET;
            int colis = AmiEtiquetaLayout.FILA_PALET_COLIS;
            int peso = AmiEtiquetaLayout.FILA_PALET_PESO;
            assertEquals("Nº 1 à Nº 12", texto(hoja, colis, 2));
            assertEquals("64,58 Kg", texto(hoja, peso, 2));
            assertEquals("Nº 13 à Nº 20", texto(hoja, colis + altura, 2));
            assertEquals("41,20 Kg", texto(hoja, peso + altura, 2));
            // Peso desconocido = celda en blanco, nunca el valor de ejemplo
            // de la plantilla.
            assertEquals("Nº 21 à Nº 21", texto(hoja, colis + 2 * altura, 2));
            assertEquals("", texto(hoja, peso + 2 * altura, 2));
        }
    }

    /**
     * Cada etiqueta de palet lleva su número arriba a la derecha, a 11 puntos:
     * en la primera fila de su bloque y en la última columna que se imprime.
     * Va en cada etiqueta y no una vez por A4, porque las dos del A4 acaban
     * pegadas en palets distintos.
     */
    @Test
    void cadaEtiquetaDePaletLlevaSuNumeroArribaALaDerecha() throws IOException {
        byte[] excel = conPalets(AmiEtiquetaLayout.FRANCE, List.of(PALET_1, PALET_2, PALET_3));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheet(AmiEtiquetaLayout.FRANCE.nombreHojaPalets());
            int altura = AmiEtiquetaLayout.ALTURA_BLOQUE_PALET;
            int primera = AmiEtiquetaLayout.FILA_PRIMER_PALET;
            int col = AmiEtiquetaLayout.COL_NUMERO_PALET;
            assertEquals("Nº1", texto(hoja, primera, col));
            assertEquals("Nº2", texto(hoja, primera + altura, col));
            assertEquals("Nº3", texto(hoja, primera + 2 * altura, col));
            var estilo = hoja.getRow(primera).getCell(col).getCellStyle();
            assertEquals(11, libro.getFontAt(estilo.getFontIndex()).getFontHeightInPoints());
            assertEquals(org.apache.poi.ss.usermodel.HorizontalAlignment.RIGHT, estilo.getAlignment());
            assertEquals(org.apache.poi.ss.usermodel.VerticalAlignment.TOP,
                    estilo.getVerticalAlignment());
            // Dentro de lo que se imprime.
            AreaReference area = new AreaReference(
                    libro.getPrintArea(libro.getSheetIndex(hoja.getSheetName())),
                    SpreadsheetVersion.EXCEL2007);
            assertEquals(col, area.getLastCell().getCol());
        }
    }

    @Test
    void elBloqueDePaletCopiadoConservaLosTextosFijosYLosAltos() throws IOException {
        // El destinatario y la destinación viven en la plantilla: los bloques
        // replicados tienen que traerlos igual que el primero.
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA, List.of(PALET_1, PALET_2));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheet(AmiEtiquetaLayout.CHINA.nombreHojaPalets());
            int altura = AmiEtiquetaLayout.ALTURA_BLOQUE_PALET;
            int destinacion = AmiEtiquetaLayout.FILA_PRIMER_PALET + 2;
            assertEquals(texto(hoja, destinacion, 2), texto(hoja, destinacion + altura, 2));
            assertEquals("CHINA", texto(hoja, destinacion + altura, 2));
            assertEquals(hoja.getRow(destinacion).getHeightInPoints(),
                    hoja.getRow(destinacion + altura).getHeightInPoints(), 0.01);
        }
    }

    @Test
    void laFilaDeSeparacionDeCadaPaletVaA70PuntosEnLasTresDestinaciones() throws IOException {
        // Fila 8 de Excel, el hueco tras cada etiqueta: la plantilla la trae a
        // 21 y el usuario la quiere a 70, en cada palet y no solo en el primero.
        for (AmiEtiquetaLayout layout : List.of(AmiEtiquetaLayout.CHINA,
                AmiEtiquetaLayout.JAPAN, AmiEtiquetaLayout.FRANCE)) {
            try (XSSFWorkbook libro = abrir(conPalets(layout, List.of(PALET_1, PALET_2, PALET_3)))) {
                XSSFSheet hoja = libro.getSheet(layout.nombreHojaPalets());
                for (int i = 0; i < 3; i++) {
                    int fila = AmiEtiquetaLayout.FILA_PALET_SEPARACION
                            + i * AmiEtiquetaLayout.ALTURA_BLOQUE_PALET;
                    assertEquals(70f, hoja.getRow(fila).getHeightInPoints(), 0.01,
                            layout.nombreHojaPalets() + ", palet " + (i + 1));
                }
            }
        }
    }

    @Test
    void separaLasPaginasCadaDosPalets() throws IOException {
        // Media página por etiqueta: el salto va tras el segundo palet, no
        // tras cada uno.
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA,
                List.of(PALET_1, PALET_2, PALET_3, PALET_1));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheet(AmiEtiquetaLayout.CHINA.nombreHojaPalets());
            int altura = AmiEtiquetaLayout.ALTURA_BLOQUE_PALET;
            int primero = AmiEtiquetaLayout.FILA_PRIMER_PALET;
            // 4 palets = 2 páginas, así que un solo salto: tras el segundo.
            assertEquals(List.of(primero + 2 * altura - 1),
                    Arrays.stream(hoja.getRowBreaks()).boxed().toList());
        }
    }

    @Test
    void elAreaDeImpresionDeLosPaletsLlegaHastaElUltimo() throws IOException {
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA, List.of(PALET_1, PALET_2, PALET_3));
        try (XSSFWorkbook libro = abrir(excel)) {
            int indice = libro.getSheetIndex(AmiEtiquetaLayout.CHINA.nombreHojaPalets());
            String area = libro.getPrintArea(indice);
            assertNotNull(area, "la hoja de palets debe conservar su área de impresión");
            AreaReference referencia = new AreaReference(area, SpreadsheetVersion.EXCEL2007);
            assertEquals(0, referencia.getFirstCell().getRow());
            assertEquals(AmiEtiquetaLayout.FILA_PRIMER_PALET
                            + 3 * AmiEtiquetaLayout.ALTURA_BLOQUE_PALET - 1,
                    referencia.getLastCell().getRow());
        }
    }

    @Test
    void elSegundoPaletDeEjemploNoSobreviveConUnSoloPalet() throws IOException {
        // La plantilla trae DOS bloques de ejemplo en la hoja de palets (para
        // enseñar que caben dos por A4). Con un solo palet, el segundo tiene
        // que desaparecer: si no, se imprime y se pega en un bulto la etiqueta
        // de ejemplo del cliente ("Nº 12 à Nº 24").
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA, List.of(PALET_1));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheet(AmiEtiquetaLayout.CHINA.nombreHojaPalets());
            int segundoBloque = AmiEtiquetaLayout.FILA_PALET_COLIS
                    + AmiEtiquetaLayout.ALTURA_BLOQUE_PALET;
            assertEquals("", texto(hoja, segundoBloque, 2));
            assertEquals("", texto(hoja, segundoBloque, 1));
        }
    }

    @Test
    void elContadorApuntadoAManoNoSobrevive() throws IOException {
        // La fila 1 de la plantilla trae un contador suelto en E1 que es un
        // apunte del cliente, no un dato del envío.
        byte[] excel = conPalets(AmiEtiquetaLayout.CHINA, List.of(PALET_1, PALET_2));
        try (XSSFWorkbook libro = abrir(excel)) {
            XSSFSheet hoja = libro.getSheet(AmiEtiquetaLayout.CHINA.nombreHojaPalets());
            assertEquals("", texto(hoja, 0, 4));
        }
    }

    @Test
    void conPaletsYCodigosExtraSalenLasTresHojasEnOrden() throws IOException {
        byte[] excel = builder.generar(AmiEtiquetaLayout.CHINA,
                List.of(etiquetaBolso("1 / 1")),
                List.of(new FilaCodigoBarrasExtra("1 / 1", "CHINA",
                        new EtiquetaArticulo("ULL753.AL0168", "Size: U", "001 IVORY",
                                "Cde: 07665", "3666598313495"),
                        null)),
                List.of(PALET_1));
        try (XSSFWorkbook libro = abrir(excel)) {
            assertEquals(3, libro.getNumberOfSheets());
            assertEquals("AMI CHINA", libro.getSheetName(0));
            assertEquals(AmiEtiquetaLayout.CHINA.nombreHojaPalets(), libro.getSheetName(1));
            assertEquals(HojaCodigosBarrasExtra.NOMBRE_HOJA, libro.getSheetName(2));
        }
    }

    /**
     * Los altos de fila corregidos de cada destinación viajan dentro del
     * bloque modelo, así que los lleva TODA etiqueta del libro y no solo la
     * primera caja: aplicarlos después de capturar el modelo dejaría la
     * segunda caja impresa distinta de la primera.
     */
    @Test
    void elAltoDeFilaCorregidoLlegaATodosLosBloques() throws IOException {
        for (AmiEtiquetaLayout layout : List.of(AmiEtiquetaLayout.CHINA,
                AmiEtiquetaLayout.JAPAN, AmiEtiquetaLayout.FRANCE)) {
            byte[] excel = builder.generar(layout,
                    List.of(etiquetaBolso("1 / 2"), etiquetaBolso("2 / 2")));
            try (XSSFWorkbook libro = abrir(excel)) {
                XSSFSheet hoja = libro.getSheetAt(0);
                layout.alturasFila().forEach((fila, alto) -> {
                    for (int bloque = 0; bloque < 2; bloque++) {
                        int absoluta = fila + bloque * layout.alturaBloque();
                        assertEquals(alto, hoja.getRow(absoluta).getHeightInPoints(), 0.01,
                                layout.nombreHoja() + " fila " + (absoluta + 1));
                    }
                });
            }
        }
    }

    private static XSSFWorkbook abrir(byte[] contenido) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(contenido));
    }

    private static String texto(XSSFSheet hoja, int fila, int col) {
        if (hoja.getRow(fila) == null || hoja.getRow(fila).getCell(col) == null) {
            return "";
        }
        return hoja.getRow(fila).getCell(col).toString().trim();
    }
}
