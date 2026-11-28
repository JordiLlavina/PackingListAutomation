package com.puntotres.packinglist.propuestas.pieles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

/**
 * Escribe en {@code target/propuestas/fichas-sinteticas/} una ficha técnica
 * de piel <b>INVENTADA</b>, para probar el centro de propuestas cuando no se
 * tiene una de verdad a mano (y para {@link FichaPielRealTool}).
 *
 * <b>No es un dato de ningún proveedor.</b> La empresa, el artículo, los
 * precios y las medidas están puestos a ojo por el asistente, con las cosas
 * que hacen difícil una ficha real: precios y superficie en pies cuadrados,
 * dos tramos, plazo en semanas. No deducir de aquí cómo son las fichas de los
 * proveedores ni afinar las instrucciones solo contra esto: para eso hacen
 * falta fichas reales.
 *
 * <pre>mvn test "-Dskip.frontend=true" "-Dtest=FichaSinteticaTool"</pre>
 */
class FichaSinteticaTool {

    static final List<String> LINEAS = List.of(
            "CONCERIA SINTETICA DI PROVA S.R.L.",
            "Via Inventata 1 - 56029 Santa Croce sull'Arno (PI) - Italia",
            "Contatto: Luca Prova - luca@sintetica.example - tel. +39 000 000 0000",
            "",
            "SCHEDA TECNICA - 20/11/2026",
            "",
            "Articolo: NAPPA PROVA SOFT          Codice: NP-2041",
            "Descrizione: vitello pieno fiore, nappa morbida, rifinizione opaca",
            "Spessore: 1,2 - 1,4 mm",
            "Superficie media della pelle: 18/22 sq.ft",
            "",
            "PREZZI (franco conceria)",
            "da 500 sq.ft      EUR 4,50 / sq.ft",
            "da 2.000 sq.ft    EUR 4,10 / sq.ft",
            "Minimo per colore: 500 sq.ft",
            "",
            "Stock service: non disponibile, produzione su ordine",
            "Consegna: 4 settimane dall'ordine",
            "Pagamento: 60 giorni data fattura",
            "",
            "(DOCUMENTO DI PROVA INVENTATO - NON E' UN'OFFERTA REALE)");

    @Test
    void escribirLaFichaInventada() throws IOException {
        Path carpeta = Path.of("target", "propuestas", "fichas-sinteticas");
        Files.createDirectories(carpeta);
        try (PDDocument documento = new PDDocument()) {
            PDPage pagina = new PDPage();
            documento.addPage(pagina);
            try (PDPageContentStream contenido = new PDPageContentStream(documento, pagina)) {
                contenido.beginText();
                contenido.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                contenido.setLeading(16);
                contenido.newLineAtOffset(60, 740);
                for (String linea : LINEAS) {
                    contenido.showText(linea);
                    contenido.newLine();
                }
                contenido.endText();
            }
            documento.save(carpeta.resolve("ficha-inventada.pdf").toFile());
        }
        System.out.println("Ficha inventada en " + carpeta.resolve("ficha-inventada.pdf").toAbsolutePath());
    }
}
