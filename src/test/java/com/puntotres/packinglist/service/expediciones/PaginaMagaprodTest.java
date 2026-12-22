package com.puntotres.packinglist.service.expediciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Lectura de las páginas reales del programa (recortadas de los HAR). */
class PaginaMagaprodTest {

    private static final URI BASE = URI.create("http://erp:8080/wicketmagaprod/wicketmagaprod/?wicket:interface=:7::::");

    private static PaginaMagaprod pagina(String fichero) {
        return PaginaMagaprod.leer(TransporteFalso.leer(fichero).getBytes(StandardCharsets.UTF_8), BASE);
    }

    @Test
    void reconoceCadaPantallaPorElNombreDeSuFormulario() {
        assertEquals(PaginaMagaprod.LOGIN, pagina("login.html").formulario());
        assertEquals(PaginaMagaprod.MENU, pagina("menu.html").formulario());
        assertEquals(PaginaMagaprod.ENTREGA, pagina("entrega-exp-con-lineas.html").formulario());
        assertEquals(PaginaMagaprod.SELECCION_EXPEDICION, pagina("sel-expedicio.html").formulario());
        assertEquals(PaginaMagaprod.CAJAS, pagina("caixes.html").formulario());
        assertEquals(PaginaMagaprod.ENTRADA_ARTICULO, pagina("entrada-article.html").formulario());
        assertEquals(PaginaMagaprod.CONSULTA_ARTICULOS, pagina("consulta-articles.html").formulario());
        assertEquals(PaginaMagaprod.CONSULTA_ENTREGADAS, pagina("consulta-entregues.html").formulario());
        assertNull(PaginaMagaprod.leer("<html><body>Page Expired</body></html>".getBytes(), BASE).formulario());
    }

    @Test
    void laAccionYLosEnlacesVanSobreLaRutaDeLaPagina() {
        PaginaMagaprod entrega = pagina("entrega-exp-con-lineas.html");
        assertEquals("http://erp:8080/wicketmagaprod/wicketmagaprod/?wicket:interface=:7:entregaMaterialExpForm::IFormSubmitListener::",
                entrega.accion().toString());
        assertEquals("id20_hf_0", entrega.campoOculto().orElseThrow());
        assertEquals("http://erp:8080/wicketmagaprod/wicketmagaprod/?wicket:interface=:7:entregaMaterialExpForm:linkLogout::ILinkListener::",
                entrega.enlace("linkLogout").orElseThrow().toString());
        assertTrue(pagina("entrada-article.html").enlace("linkTornar").isPresent());
        assertTrue(entrega.enlace("linkTornar").isEmpty());
    }

    @Test
    void leeLaLineaDeEstadoYLaCasillaDeForzar() {
        PaginaMagaprod entrega = pagina("entrega-exp-con-lineas.html");
        assertEquals(new EstadoExpedicion(1532, 1, 1), entrega.estado().orElseThrow());
        assertTrue(entrega.casillaMarcada("ckForsar"));
        assertTrue(pagina("menu.html").estado().isEmpty());
    }

    @Test
    void laTablaDeLaPantallaDeEntregaTraeCajaYPaletEnSuOrden() {
        List<LineaEntregada> lineas = pagina("entrega-exp-con-lineas.html").lineas();
        assertEquals(List.of(new LineaEntregada("F-PD1507", null, new BigDecimal("12.00"), 1, 1)), lineas);
    }

    @Test
    void laConsultaDeCajasTraePaletYCajaAlReves() {
        List<LineaEntregada> lineas = pagina("consulta-entregues.html").lineas();
        assertEquals(4, lineas.size());
        LineaEntregada primera = lineas.get(0);
        assertEquals("R-MFL1600", primera.codigo());
        assertEquals("MICROFIBRA LYLIANE 16 BLANCA", primera.descripcion());
        assertEquals(new BigDecimal("4.00"), primera.cantidad());
        assertEquals(6, primera.caja());
        assertEquals(1, primera.palet());
        assertEquals("HILO SERAFIL AMANN 1200MTS/Nº40 NEGRO 4000", lineas.get(2).descripcion());
    }

    @Test
    void elMaterialDeLaExpedicionConLoPendiente() {
        List<MaterialExpedicion> material = pagina("consulta-articles.html").material();
        assertEquals(List.of("F-CI00", "F-PD1507", "R-FA5", "R-HLA326", "R-PP00"),
                material.stream().map(MaterialExpedicion::codigo).toList());
        MaterialExpedicion ci = material.get(0);
        assertEquals("MARCADO INTERIOR MADE IN SPAIN A FU", ci.descripcion());
        assertEquals(0, new BigDecimal("6").compareTo(ci.pendiente()));
        assertEquals(0, BigDecimal.ZERO.compareTo(material.get(1).pendiente()));
        // Servido de más (1 de 0,19): no queda nada, nunca negativo.
        assertEquals(0, BigDecimal.ZERO.compareTo(material.get(3).pendiente()));
    }

    @Test
    void laFichaDelArticuloConSuDescripcionYLaCantidadPropuesta() {
        ArticuloConsultado ficha = pagina("entrada-article.html").articuloConsultado();
        assertEquals("F-PD1507", ficha.codigo());
        assertEquals("PIQUETE D 18883/15 /LAITON VIBRE", ficha.descripcion());
        assertEquals(new BigDecimal("12"), ficha.cantidadPropuesta());
        assertEquals(new EstadoExpedicion(1532, 1, 1), ficha.estado());
    }

    @Test
    void losTiposDeCajaSalenOrdenadosPorSusMedidas() {
        FormularioCaja formulario = pagina("caixes.html").formularioCaja();
        assertEquals(List.of("35 x 35 x 13,3", "35 x 35 x 30", "44 x 36,5 x 21", "60 x 26 x 42", "60 x 40 x 40",
                "80 x 80 x 160", "85 x 52 x 48", "160 x 16 x 16"),
                formulario.tipos().stream().map(TipoCaja::nombre).toList());
        assertEquals("26", formulario.tipoPropuesto());
        assertEquals(6, formulario.cajaPropuesta());
        assertEquals(1, formulario.paletPropuesto());
    }

    @Test
    void lasCajasMasUsadasVanDelanteYSeReconocenComoLasEscribaElErp() {
        List<TipoCaja> tipos = new java.util.ArrayList<>(List.of(TipoCaja.de("1", "35 x 35 x 13.3"),
                TipoCaja.de("2", "160 X 30 x 30"), TipoCaja.de("3", "40 x 60 x 40"), TipoCaja.de("4", "60x40x40"),
                TipoCaja.de("5", "SOBRE GRANDE")));
        tipos.sort(TipoCaja.ORDEN);
        List<String> masUsadas = List.of("60 x 40 x 40", "160 x 30 x 30");
        // Las del mismo grupo siguen ordenadas por medidas; 40x60x40 no es 60x40x40 (el orden cuenta).
        assertEquals(List.of("60 x 40 x 40", "160 x 30 x 30", "35 x 35 x 13,3", "40 x 60 x 40", "SOBRE GRANDE"),
                TipoCaja.masUsadasPrimero(tipos, masUsadas).stream().map(TipoCaja::nombre).toList());
        assertEquals(false, TipoCaja.de("5", "SOBRE GRANDE").esUnaDe(List.of("SOBRE GRANDE")));
    }

    @Test
    void unTipoDeCajaQueNoSonTresMedidasVaAlFinalTalCual() {
        List<TipoCaja> tipos = new java.util.ArrayList<>(List.of(TipoCaja.de("9", "SOBRE GRANDE"),
                TipoCaja.de("2", "40 x 30 x 20")));
        tipos.sort(TipoCaja.ORDEN);
        assertEquals(List.of("40 x 30 x 20", "SOBRE GRANDE"), tipos.stream().map(TipoCaja::nombre).toList());
    }

    @Test
    void losMensajesDelPanelDeAvisos() {
        assertEquals(List.of("Codi de Barres Incorrecte"), pagina("error-feedback.html").mensajes());
        assertTrue(pagina("entrega-exp-con-lineas.html").mensajes().isEmpty());
    }

    @Test
    void unaPaginaEnLatin1SeLeeBienAunqueLaCabeceraDigaUtf8() {
        String html = "<html><body><form action=\"?wicket:interface=:8:consultaArticlesForm::IFormSubmitListener::\">"
                + "<table><tr><th>Article</th><th></th><th>Qtt.</th><th>Q.S.</th></tr>"
                + "<tr><td><span>R-HLA326</span></td><td><span>HILO Nº40 CAÑAMO</span></td>"
                + "<td><span>0,19</span></td><td><span>1,00</span></td></tr></table></form></body></html>";
        byte[] latin1 = html.getBytes(Charset.forName("ISO-8859-1"));
        MaterialExpedicion fila = PaginaMagaprod.leer(latin1, BASE).material().get(0);
        assertEquals("HILO Nº40 CAÑAMO", fila.descripcion());
    }

    @Test
    void losNumerosDelErpLlevanComaDecimal() {
        assertEquals(new BigDecimal("0.582"), PaginaMagaprod.numero("0,582"));
        assertEquals(new BigDecimal("1234.50"), PaginaMagaprod.numero("1.234,50"));
        assertNull(PaginaMagaprod.numero(""));
        assertNull(PaginaMagaprod.numero("abc"));
        assertFalse(PaginaMagaprod.leer("<html></html>".getBytes(), BASE).estado().isPresent());
    }
}
