package com.puntotres.packinglist.service.expediciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.service.expediciones.ErrorMagaprod.Motivo;

/**
 * El recorrido por el programa del ERP con un transporte falso: qué
 * formularios se envían, con qué campos, y qué pasa cuando la sesión caduca o
 * la conexión se corta.
 */
class ConexionMagaprodTest {

    private static final URI BASE = URI.create("http://erp:8080/wicketmagaprod/wicketmagaprod/");

    private final TransporteFalso erp = new TransporteFalso();
    private final ConexionMagaprod conexion = new ConexionMagaprod(erp, BASE);

    private void entrar() {
        erp.pagina("login.html").pagina("menu.html");
        conexion.entrar("1", "");
    }

    private void abrirCaja() {
        entrar();
        erp.pagina("entrega-exp-sin-expedicion.html").pagina("sel-expedicio.html").pagina("caixes.html");
        conexion.abrirExpedicion(1532);
        erp.pagina("entrega-exp-con-lineas.html");
        conexion.elegirCaja("26", 6, 1);
    }

    @Test
    void entraConUsuarioYContrasenaYElCampoOculto() {
        entrar();
        assertTrue(conexion.conectada());
        Map<String, String> login = erp.ultimoPost().mapa();
        assertEquals(Map.of("id1_hf_0", "", "txUser", "1", "txPassword", "", "Login", "Acceptar"), login);
        assertTrue(erp.ultimoPost().uri().toString().endsWith("?wicket:interface=:0:loginForm::IFormSubmitListener::"));
    }

    @Test
    void siElErpVuelveALaPantallaDeEntradaElUsuarioNoVale() {
        erp.pagina("login.html").pagina("login.html");
        ErrorMagaprod e = assertThrows(ErrorMagaprod.class, () -> conexion.entrar("9", "x"));
        assertEquals(Motivo.DATOS, e.getMotivo());
        assertFalse(conexion.conectada());
    }

    @Test
    void abrirLaExpedicionPulsaIExpYDejaElegirLaCajaSinAceptarNinguna() {
        entrar();
        erp.pagina("entrega-exp-sin-expedicion.html").pagina("sel-expedicio.html").pagina("caixes.html");
        FormularioCaja formulario = conexion.abrirExpedicion(1532);

        List<TransporteFalso.Peticion> posts = erp.posts();
        assertEquals("Entrega Expedicio", posts.get(1).mapa().get("btEntregaExp"));
        Map<String, String> iExp = posts.get(2).mapa();
        assertEquals("I.Exp.", iExp.get("btIniciExpedicio"));
        assertEquals("", iExp.get("txArticle"));
        assertEquals("on", iExp.get("ckForsar"));
        assertEquals("1532", posts.get(3).mapa().get("txExpedicio"));
        assertEquals("Acceptar", posts.get(3).mapa().get("Acceptar"));
        assertEquals(4, posts.size(), "no se acepta ninguna caja sin que la elija el usuario");

        assertEquals(6, formulario.cajaPropuesta());
        assertEquals(1532, conexion.expedicion());
    }

    @Test
    void elegirLaCajaEnviaTipoNumeroYPalet() {
        abrirCaja();
        assertEquals(Map.of("id23_hf_0", "", "cbTipusCaixa", "26", "txtNumCaixa", "6", "txtNumPalet", "1",
                "Acceptar", "Acceptar"), erp.ultimoPost().mapa());
        assertEquals(new ConexionMagaprod.CajaAbierta("26", 6, 1), conexion.caja());
    }

    @Test
    void consultarUnArticuloLoEnviaSinBotonComoElOnchangeDelPrograma() {
        abrirCaja();
        erp.pagina("entrada-article.html");
        ArticuloConsultado ficha = conexion.consultarArticulo(" F-PD1507 ", true);

        assertEquals(Map.of("id20_hf_0", "", "txArticle", "F-PD1507", "ckForsar", "on"), erp.ultimoPost().mapa());
        assertEquals("PIQUETE D 18883/15 /LAITON VIBRE", ficha.descripcion());
        assertEquals(new BigDecimal("12"), ficha.cantidadPropuesta());
    }

    @Test
    void sinForzarNoSeMandaLaCasilla() {
        abrirCaja();
        erp.pagina("entrada-article.html");
        conexion.consultarArticulo("F-PD1507", false);
        assertFalse(erp.ultimoPost().mapa().containsKey("ckForsar"));
    }

    @Test
    void unCodigoDeMasDeDoceCaracteresNoSeManda() {
        abrirCaja();
        int antes = erp.peticiones.size();
        ErrorMagaprod e = assertThrows(ErrorMagaprod.class, () -> conexion.consultarArticulo("QULL027.AL216", true));
        assertEquals(Motivo.DATOS, e.getMotivo());
        assertEquals(antes, erp.peticiones.size());
    }

    @Test
    void unArticuloQueElErpNoReconoceDevuelveSuMensaje() {
        abrirCaja();
        String conAviso = TransporteFalso.leer("entrega-exp-con-lineas.html").replace("</form>",
                "</form><ul class=\"feedbackPanel\"><li class=\"feedbackPanelERROR\">"
                        + "<span class=\"feedbackPanelERROR\">Article inexistent</span></li></ul>");
        erp.paginaHtml(conAviso);
        ErrorMagaprod e = assertThrows(ErrorMagaprod.class, () -> conexion.consultarArticulo("NOEXISTE", true));
        assertEquals(Motivo.DATOS, e.getMotivo());
        assertEquals("Article inexistent", e.getMessage());
    }

    @Test
    void confirmarEnviaLaCantidadConComaYSinElCodigoDesactivado() {
        abrirCaja();
        erp.pagina("entrada-article.html");
        conexion.consultarArticulo("F-PD1507", true);
        erp.pagina("entrega-exp-con-lineas.html");
        List<LineaEntregada> lineas = conexion.confirmarCantidad(new BigDecimal("0.5820"));

        assertEquals(Map.of("id1b_hf_0", "", "txQuantitat", "0,582", "Acceptar", "Acceptar"), erp.ultimoPost().mapa());
        assertEquals(1, lineas.size());
    }

    @Test
    void laCantidadSePasaAlFormatoDelPrograma() {
        assertEquals("12", ConexionMagaprod.cantidadParaErp(new BigDecimal("12.000")));
        assertEquals("100", ConexionMagaprod.cantidadParaErp(new BigDecimal("1E+2")));
        assertEquals("0,5", ConexionMagaprod.cantidadParaErp(new BigDecimal("0.50")));
        assertThrows(ErrorMagaprod.class, () -> ConexionMagaprod.cantidadParaErp(BigDecimal.ZERO));
        assertThrows(ErrorMagaprod.class, () -> ConexionMagaprod.cantidadParaErp(new BigDecimal("1.2345")));
        assertThrows(ErrorMagaprod.class, () -> ConexionMagaprod.cantidadParaErp(new BigDecimal("1234567")));
    }

    @Test
    void siSeCortaAlConfirmarNoSeReintentaYSeAvisaDeQueNoSeSabe() {
        abrirCaja();
        erp.pagina("entrada-article.html");
        conexion.consultarArticulo("F-PD1507", true);
        int postsAntes = erp.posts().size();
        erp.fallarSiguientePost = new IOException("Connection reset");

        ErrorMagaprod e = assertThrows(ErrorMagaprod.class, () -> conexion.confirmarCantidad(BigDecimal.TEN));
        assertEquals(Motivo.RESPUESTA_INCIERTA, e.getMotivo());
        assertEquals(postsAntes + 1, erp.posts().size(), "un solo intento");
    }

    @Test
    void siLaSesionHaCaducadoAlConfirmarTampocoSeReintenta() {
        abrirCaja();
        erp.pagina("entrada-article.html");
        conexion.consultarArticulo("F-PD1507", true);
        erp.pagina("login.html");
        ErrorMagaprod e = assertThrows(ErrorMagaprod.class, () -> conexion.confirmarCantidad(BigDecimal.TEN));
        assertEquals(Motivo.RESPUESTA_INCIERTA, e.getMotivo());
        assertEquals(0, erp.pendientes());
    }

    @Test
    void siLaSesionCaducaAlConsultarVuelveAEntrarReabreExpedicionYCajaYRepite() {
        abrirCaja();
        erp.pagina("login.html") // la consulta cae en la pantalla de entrada
                .pagina("login.html").pagina("menu.html") // vuelve a entrar
                .pagina("entrega-exp-sin-expedicion.html").pagina("sel-expedicio.html").pagina("caixes.html")
                .pagina("entrega-exp-con-lineas.html") // la caja, otra vez
                .pagina("entrada-article.html"); // y la consulta repetida

        ArticuloConsultado ficha = conexion.consultarArticulo("F-PD1507", true);

        assertEquals("F-PD1507", ficha.codigo());
        assertEquals(0, erp.pendientes());
        List<TransporteFalso.Peticion> posts = erp.posts();
        Map<String, String> cajaReabierta = posts.get(posts.size() - 2).mapa();
        assertEquals("6", cajaReabierta.get("txtNumCaixa"));
        assertEquals("26", cajaReabierta.get("cbTipusCaixa"));
        assertEquals("F-PD1507", erp.ultimoPost().mapa().get("txArticle"));
    }

    @Test
    void cambiarDeArticuloConLaFichaAbiertaVuelveAntesConTornar() {
        abrirCaja();
        erp.pagina("entrada-article.html");
        conexion.consultarArticulo("F-PD1507", true);
        erp.pagina("entrega-exp-con-lineas.html").pagina("entrada-article.html");
        conexion.consultarArticulo("R-PP00", true);

        TransporteFalso.Peticion tornar = erp.peticiones.get(erp.peticiones.size() - 3);
        assertEquals("GET", tornar.metodo());
        assertTrue(tornar.uri().toString().contains("linkTornar"));
    }

    @Test
    void elMaterialPulsaTotsYVuelveConTornar() {
        abrirCaja();
        erp.pagina("consulta-articles.html").pagina("entrega-exp-con-lineas.html");
        List<MaterialExpedicion> material = conexion.material();

        assertEquals(5, material.size());
        assertEquals("Tots", erp.ultimoPost().mapa().get("btConsultaTots"));
        assertTrue(erp.peticiones.get(erp.peticiones.size() - 1).uri().toString().contains("linkTornar"));
        assertEquals(0, erp.pendientes());
    }

    @Test
    void elContenidoPulsaCaixes() {
        abrirCaja();
        erp.pagina("consulta-entregues.html").pagina("entrega-exp-con-lineas.html");
        List<LineaEntregada> lineas = conexion.contenido();
        assertEquals(4, lineas.size());
        assertEquals("Caixes", erp.ultimoPost().mapa().get("btConsultaCaixes"));
    }

    @Test
    void sinRedNoHayErrorDeDatosSinoDeConexion() {
        TransporteMagaprod sinRed = new TransporteMagaprod() {
            @Override
            public Respuesta get(URI uri) throws IOException {
                throw new java.net.ConnectException("Connection refused");
            }

            @Override
            public Respuesta post(URI uri, List<Campo> campos) throws IOException {
                throw new java.net.ConnectException("Connection refused");
            }
        };
        ErrorMagaprod e = assertThrows(ErrorMagaprod.class,
                () -> new ConexionMagaprod(sinRed, BASE).entrar("1", ""));
        assertEquals(Motivo.SIN_CONEXION, e.getMotivo());
    }

    @Test
    void sinCajaAbiertaNoSeConsultaNada() {
        entrar();
        ErrorMagaprod e = assertThrows(ErrorMagaprod.class, () -> conexion.consultarArticulo("F-PD1507", true));
        assertEquals(Motivo.DATOS, e.getMotivo());
    }
}
