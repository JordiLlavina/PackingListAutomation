package com.puntotres.packinglist.service.expediciones;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.puntotres.packinglist.service.expediciones.ErrorMagaprod.Motivo;
import com.puntotres.packinglist.service.expediciones.TransporteMagaprod.Campo;
import com.puntotres.packinglist.service.expediciones.TransporteMagaprod.Respuesta;

/**
 * Una sesión con el programa de expediciones del ERP, manejado como lo haría
 * una persona con el navegador: entra, abre la expedición, abre la caja y va
 * metiendo artículos, pulsando los mismos botones que tiene la pantalla vieja.
 *
 * <p>Es un robot y no un cliente de una API porque el programa no la tiene
 * (Apache Wicket: cada acción es un formulario que contesta una redirección a
 * la página siguiente, y el estado vive en la sesión del servidor). Por eso
 * todo pasa por la última página leída ({@link #pagina}): de ella sale a dónde
 * enviar y el nombre del campo oculto.
 *
 * <p>Lo que NO se puede deshacer es {@link #confirmarCantidad}: cada línea se
 * graba en el ERP al aceptarla, y la pantalla vieja tiene el botón de borrar
 * comentado. Por eso esa operación nunca se reintenta: si la conexión se corta
 * a mitad, se avisa con {@link Motivo#RESPUESTA_INCIERTA} y se mira «En cajas»
 * antes de repetir. Las demás solo leen o navegan, y si la sesión del ERP ha
 * caducado se rehacen solas una vez ({@link #recuperar}): se vuelve a entrar y
 * a abrir la expedición y la caja que se tenían.
 *
 * <p>Los métodos van sincronizados: la sesión del ERP es una sola y dos
 * peticiones a la vez (dos pestañas) se pisarían la versión de la página.
 */
public class ConexionMagaprod {

    /** El campo {@code txArticle} del programa tiene {@code maxlength=12}. */
    public static final int MAX_CODIGO = 12;
    /** El campo {@code txQuantitat} tiene {@code maxlength=6}. */
    public static final int MAX_CANTIDAD = 6;
    private static final int MAX_REDIRECCIONES = 5;

    private final TransporteMagaprod transporte;
    private final URI base;

    private PaginaMagaprod pagina;
    private String usuario;
    private String password;
    private Integer expedicion;
    private CajaAbierta caja;

    /** Lo necesario para volver a abrir la caja tras rehacer la sesión. */
    public record CajaAbierta(String tipoId, int numero, int palet) {
    }

    public ConexionMagaprod(TransporteMagaprod transporte, URI base) {
        this.transporte = transporte;
        this.base = base.toString().endsWith("/") ? base : URI.create(base + "/");
    }

    public synchronized boolean conectada() {
        return usuario != null;
    }

    public synchronized String usuario() {
        return usuario;
    }

    public synchronized Integer expedicion() {
        return expedicion;
    }

    public synchronized CajaAbierta caja() {
        return caja;
    }

    /** El estado que pinta la última página leída, si lo pinta. */
    public synchronized EstadoExpedicion estado() {
        return pagina == null ? null : pagina.estado().orElse(null);
    }

    // ------------------------------------------------------------------ sesión

    /** Entra con el usuario del ERP. La contraseña solo vive en memoria, para rehacer la sesión. */
    public synchronized void entrar(String usuario, String password) {
        if (usuario == null || usuario.isBlank()) {
            throw new ErrorMagaprod(Motivo.DATOS, "Falta el usuario del ERP");
        }
        String clave = password == null ? "" : password;
        login(usuario.trim(), clave);
        this.usuario = usuario.trim();
        this.password = clave;
        this.expedicion = null;
        this.caja = null;
    }

    /** Sale del ERP (Logout) y olvida todo. Un fallo al salir no importa: la sesión caduca sola. */
    public synchronized void salir() {
        try {
            if (pagina != null) {
                var logout = pagina.enlace("linkLogout");
                if (logout.isPresent()) {
                    seguir(transporte.get(logout.get()), logout.get());
                }
            }
        } catch (IOException | RuntimeException e) {
            // Se olvida igual.
        }
        pagina = null;
        usuario = null;
        password = null;
        expedicion = null;
        caja = null;
    }

    // -------------------------------------------------------------- expedición

    /**
     * Abre la expedición (botón «I.Exp.» y su número) y deja el programa en
     * la pantalla de cajas: devuelve los tipos y lo que el ERP propone. No
     * acepta ninguna caja por su cuenta, porque aceptar una caja nueva la crea.
     */
    public synchronized FormularioCaja abrirExpedicion(int numero) {
        exigirSesion();
        if (numero <= 0) {
            throw new ErrorMagaprod(Motivo.DATOS, "El número de expedición tiene que ser mayor que 0");
        }
        return conRecuperacion(() -> {
            irAEntrega();
            enviar(camposEntrega("btIniciExpedicio", "I.Exp."));
            exigir(PaginaMagaprod.SELECCION_EXPEDICION, "abrir la selección de expedición");
            enviar(List.of(new Campo("txExpedicio", Integer.toString(numero)), new Campo("Acceptar", "Acceptar")));
            if (pagina.es(PaginaMagaprod.SELECCION_EXPEDICION)) {
                throw rechazo("El ERP no ha aceptado la expedición " + numero);
            }
            expedicion = numero;
            caja = null;
            if (pagina.es(PaginaMagaprod.ENTREGA)) {
                enviar(camposEntrega("btIniciCaixa", "I.Cai."));
            }
            exigir(PaginaMagaprod.CAJAS, "abrir la expedición");
            return pagina.formularioCaja();
        });
    }

    /** Botón «I.Cai.»: la pantalla de cajas, para abrir otra (o reabrir una). */
    public synchronized FormularioCaja abrirFormularioCaja() {
        exigirExpedicion();
        return conRecuperacion(() -> {
            if (!pagina.es(PaginaMagaprod.CAJAS)) {
                asegurarEntrega();
                enviar(camposEntrega("btIniciCaixa", "I.Cai."));
            }
            exigir(PaginaMagaprod.CAJAS, "abrir la pantalla de cajas");
            return pagina.formularioCaja();
        });
    }

    /**
     * Acepta la caja: la abre si es nueva y la reabre si ya existía. A partir
     * de aquí las líneas caen en ella.
     */
    public synchronized EstadoExpedicion elegirCaja(String tipoId, int numero, int palet) {
        exigirExpedicion();
        if (tipoId == null || tipoId.isBlank()) {
            throw new ErrorMagaprod(Motivo.DATOS, "Falta el tipo de caja");
        }
        if (numero <= 0 || palet <= 0) {
            throw new ErrorMagaprod(Motivo.DATOS, "La caja y el palet tienen que ser mayores que 0");
        }
        return conRecuperacion(() -> {
            if (!pagina.es(PaginaMagaprod.CAJAS)) {
                asegurarEntrega();
                enviar(camposEntrega("btIniciCaixa", "I.Cai."));
                exigir(PaginaMagaprod.CAJAS, "abrir la pantalla de cajas");
            }
            aceptarCaja(tipoId, numero, palet);
            caja = new CajaAbierta(tipoId, numero, palet);
            return pagina.estado().orElse(null);
        });
    }

    // --------------------------------------------------------------- artículos

    /**
     * Teclea el código en «Article» (el programa lo envía al cambiar el campo,
     * sin botón) y devuelve la ficha que contesta el ERP con la cantidad
     * propuesta. Todavía no se graba nada.
     *
     * @param forzar la casilla «Forçar entrega», marcada de partida en el programa:
     *               deja meter artículos que no son de la expedición
     */
    public synchronized ArticuloConsultado consultarArticulo(String codigo, boolean forzar) {
        exigirCaja();
        String limpio = codigo == null ? "" : codigo.trim();
        if (limpio.isEmpty()) {
            throw new ErrorMagaprod(Motivo.DATOS, "Falta el código del artículo");
        }
        if (limpio.length() > MAX_CODIGO) {
            throw new ErrorMagaprod(Motivo.DATOS, "El programa del ERP solo admite códigos de hasta "
                    + MAX_CODIGO + " caracteres y «" + limpio + "» tiene " + limpio.length());
        }
        return conRecuperacion(() -> {
            asegurarEntrega();
            List<Campo> campos = new ArrayList<>();
            campos.add(new Campo("txArticle", limpio));
            if (forzar) {
                campos.add(new Campo("ckForsar", "on"));
            }
            enviar(campos);
            if (pagina.es(PaginaMagaprod.ENTREGA)) {
                throw rechazo("El ERP no ha reconocido el artículo «" + limpio + "»");
            }
            exigir(PaginaMagaprod.ENTRADA_ARTICULO, "consultar el artículo");
            return pagina.articuloConsultado();
        });
    }

    /**
     * Graba la línea: la cantidad de la ficha abierta va a la caja abierta.
     * NUNCA se reintenta (ver la clase).
     *
     * @return las líneas que enseña la pantalla de entrega después de grabar
     */
    public synchronized List<LineaEntregada> confirmarCantidad(BigDecimal cantidad) {
        exigirCaja();
        if (pagina == null || !pagina.es(PaginaMagaprod.ENTRADA_ARTICULO)) {
            throw new ErrorMagaprod(Motivo.DATOS, "No hay ningún artículo consultado: vuelve a teclear el código");
        }
        String texto = cantidadParaErp(cantidad);
        List<Campo> campos = new ArrayList<>();
        pagina.campoOculto().ifPresent(n -> campos.add(new Campo(n, "")));
        campos.add(new Campo("txQuantitat", texto));
        campos.add(new Campo("Acceptar", "Acceptar"));
        URI accion = pagina.accion();
        try {
            seguir(transporte.post(accion, campos), accion);
        } catch (IOException e) {
            pagina = null;
            throw new ErrorMagaprod(Motivo.RESPUESTA_INCIERTA, "Se ha cortado la conexión al grabar la línea y no "
                    + "se sabe si el ERP la ha guardado. Mira «En cajas» antes de volver a añadirla.", e);
        }
        if (pagina.es(PaginaMagaprod.ENTRADA_ARTICULO)) {
            throw rechazo("El ERP no ha aceptado la cantidad " + texto);
        }
        if (pagina.es(PaginaMagaprod.LOGIN) || pagina.formulario() == null) {
            pagina = null;
            throw new ErrorMagaprod(Motivo.RESPUESTA_INCIERTA, "La sesión del ERP había caducado al grabar la "
                    + "línea: lo normal es que no se haya guardado, pero mira «En cajas» antes de volver a añadirla.");
        }
        if (!pagina.es(PaginaMagaprod.ENTREGA)) {
            throw new ErrorMagaprod(Motivo.RESPUESTA_INCIERTA, "El ERP ha contestado una página inesperada al grabar "
                    + "la línea. Mira «En cajas» antes de volver a añadirla.");
        }
        return pagina.lineas();
    }

    /** Vuelve de la ficha sin grabar (enlace «Tornar»). Sin ficha abierta no hace nada. */
    public synchronized void cancelarArticulo() {
        if (pagina == null || !pagina.es(PaginaMagaprod.ENTRADA_ARTICULO)) {
            return;
        }
        conRecuperacion(() -> {
            tornar();
            return null;
        });
    }

    // ---------------------------------------------------------------- consultas

    /** Botón «Tots»: todo el material de la expedición con lo necesario y lo servido. */
    public synchronized List<MaterialExpedicion> material() {
        exigirCaja();
        return conRecuperacion(() -> {
            asegurarEntrega();
            enviar(camposEntrega("btConsultaTots", "Tots"));
            exigir(PaginaMagaprod.CONSULTA_ARTICULOS, "consultar el material de la expedición");
            List<MaterialExpedicion> material = pagina.material();
            tornar();
            return material;
        });
    }

    /** Botón «Caixes»: las líneas ya grabadas en la expedición, con su caja y su palet. */
    public synchronized List<LineaEntregada> contenido() {
        exigirCaja();
        return conRecuperacion(() -> {
            asegurarEntrega();
            enviar(camposEntrega("btConsultaCaixes", "Caixes"));
            exigir(PaginaMagaprod.CONSULTA_ENTREGADAS, "consultar las cajas");
            List<LineaEntregada> lineas = pagina.lineas();
            tornar();
            return lineas;
        });
    }

    // ------------------------------------------------------------- por dentro

    /** {@code 12.000} → {@code 12}, {@code 0.5820} → {@code 0,582}: como se teclea en el programa. */
    static String cantidadParaErp(BigDecimal cantidad) {
        if (cantidad == null || cantidad.signum() <= 0) {
            throw new ErrorMagaprod(Motivo.DATOS, "La cantidad tiene que ser mayor que 0");
        }
        if (cantidad.scale() > 3 && cantidad.setScale(3, RoundingMode.DOWN).compareTo(cantidad) != 0) {
            throw new ErrorMagaprod(Motivo.DATOS, "La cantidad admite como mucho tres decimales");
        }
        String texto = cantidad.stripTrailingZeros().toPlainString().replace('.', ',');
        if (texto.length() > MAX_CANTIDAD) {
            throw new ErrorMagaprod(Motivo.DATOS, "El programa del ERP solo admite cantidades de hasta "
                    + MAX_CANTIDAD + " caracteres («" + texto + "»)");
        }
        return texto;
    }

    private void login(String usuario, String password) {
        obtener(base);
        if (!pagina.es(PaginaMagaprod.LOGIN)) {
            // Una sesión que seguía viva: se sale y se vuelve a entrar.
            var logout = pagina.enlace("linkLogout");
            if (logout.isPresent()) {
                obtener(logout.get());
            }
            if (!pagina.es(PaginaMagaprod.LOGIN)) {
                obtener(base);
            }
        }
        exigir(PaginaMagaprod.LOGIN, "abrir la pantalla de entrada");
        List<Campo> campos = new ArrayList<>();
        campos.add(new Campo("txUser", usuario));
        campos.add(new Campo("txPassword", password));
        campos.add(new Campo("Login", "Acceptar"));
        enviar(campos);
        if (pagina.es(PaginaMagaprod.LOGIN)) {
            List<String> mensajes = pagina.mensajes();
            throw new ErrorMagaprod(Motivo.DATOS, mensajes.isEmpty()
                    ? "El ERP no ha aceptado el usuario o la contraseña"
                    : "El ERP no deja entrar: " + String.join(" · ", mensajes));
        }
    }

    private void irAEntrega() {
        if (pagina != null && pagina.es(PaginaMagaprod.ENTRADA_ARTICULO)) {
            tornar();
        }
        if (pagina != null && pagina.es(PaginaMagaprod.ENTREGA)) {
            return;
        }
        if (pagina == null || !pagina.es(PaginaMagaprod.MENU)) {
            obtener(URI.create(base + "?wicket:bookmarkablePage=:inducontrol.magaprod.wicket.Menu"));
        }
        exigir(PaginaMagaprod.MENU, "volver al menú del programa");
        enviar(List.of(new Campo("btEntregaExp", "Entrega Expedicio")));
        exigir(PaginaMagaprod.ENTREGA, "abrir la entrega de expediciones");
    }

    /**
     * Deja el programa en la pantalla de entrega, con la expedición y la caja
     * abiertas. Desde la pantalla de cajas (se abrió y no se eligió ninguna)
     * se vuelve aceptando otra vez la caja que se tenía, que solo la reabre:
     * el «Cancel.lar» de esa pantalla no se sabe a dónde lleva.
     */
    private void asegurarEntrega() {
        if (pagina != null && (pagina.es(PaginaMagaprod.ENTRADA_ARTICULO)
                || pagina.es(PaginaMagaprod.CONSULTA_ARTICULOS) || pagina.es(PaginaMagaprod.CONSULTA_ENTREGADAS))) {
            tornar();
        }
        if (pagina != null && pagina.es(PaginaMagaprod.CAJAS) && caja != null) {
            aceptarCaja(caja.tipoId(), caja.numero(), caja.palet());
        }
        if (pagina == null || !pagina.es(PaginaMagaprod.ENTREGA)) {
            throw new ErrorMagaprod(Motivo.SESION, "El programa del ERP no está en la pantalla de entrega");
        }
    }

    private void aceptarCaja(String tipoId, int numero, int palet) {
        enviar(List.of(new Campo("cbTipusCaixa", tipoId), new Campo("txtNumCaixa", Integer.toString(numero)),
                new Campo("txtNumPalet", Integer.toString(palet)), new Campo("Acceptar", "Acceptar")));
        if (pagina.es(PaginaMagaprod.CAJAS)) {
            throw rechazo("El ERP no ha aceptado la caja " + numero);
        }
        exigir(PaginaMagaprod.ENTREGA, "abrir la caja");
    }

    /**
     * Los campos que el navegador manda con el formulario de entrega al pulsar
     * un botón: el código vacío, la casilla de forzar como esté y el botón.
     */
    private List<Campo> camposEntrega(String boton, String texto) {
        List<Campo> campos = new ArrayList<>();
        campos.add(new Campo("txArticle", ""));
        if (pagina.casillaMarcada("ckForsar")) {
            campos.add(new Campo("ckForsar", "on"));
        }
        campos.add(new Campo(boton, texto));
        return campos;
    }

    private void tornar() {
        var tornar = pagina.enlace("linkTornar")
                .orElseThrow(() -> new ErrorMagaprod(Motivo.SESION, "La página del ERP no tiene «Tornar»"));
        obtener(tornar);
    }

    /** Envía el formulario de la página actual con su campo oculto delante. */
    private void enviar(List<Campo> campos) {
        if (pagina == null || pagina.formulario() == null) {
            throw new ErrorMagaprod(Motivo.SESION, "No hay ninguna página del ERP abierta");
        }
        List<Campo> todos = new ArrayList<>();
        pagina.campoOculto().ifPresent(n -> todos.add(new Campo(n, "")));
        todos.addAll(campos);
        URI accion = pagina.accion();
        try {
            seguir(transporte.post(accion, todos), accion);
        } catch (IOException e) {
            pagina = null;
            throw sinConexion(e);
        }
    }

    private void obtener(URI uri) {
        try {
            seguir(transporte.get(uri), uri);
        } catch (IOException e) {
            pagina = null;
            throw sinConexion(e);
        }
    }

    /** Sigue las redirecciones de Wicket hasta una página y la deja como actual. */
    private void seguir(Respuesta respuesta, URI desde) throws IOException {
        URI url = desde;
        for (int i = 0; respuesta.esRedireccion(); i++) {
            if (i >= MAX_REDIRECCIONES) {
                throw new ErrorMagaprod(Motivo.SESION, "El ERP redirige sin parar");
            }
            url = PaginaMagaprod.resolver(url, respuesta.location().replace(" ", "%20"));
            respuesta = transporte.get(url);
        }
        if (respuesta.estado() >= 400) {
            pagina = null;
            throw new ErrorMagaprod(Motivo.SESION, "El ERP ha contestado un error " + respuesta.estado());
        }
        pagina = PaginaMagaprod.leer(respuesta.cuerpo(), url);
    }

    private void exigir(String formulario, String accion) {
        if (pagina == null || !pagina.es(formulario)) {
            String en = pagina == null ? "ninguna" : String.valueOf(pagina.formulario());
            throw new ErrorMagaprod(Motivo.SESION, "No se ha podido " + accion + " en el ERP (página: " + en + ")");
        }
    }

    /** El ERP se ha quedado en la misma pantalla: su mensaje, si lo da, es el motivo. */
    private ErrorMagaprod rechazo(String porDefecto) {
        List<String> mensajes = pagina == null ? List.of() : pagina.mensajes();
        return new ErrorMagaprod(Motivo.DATOS, mensajes.isEmpty() ? porDefecto : String.join(" · ", mensajes));
    }

    private static ErrorMagaprod sinConexion(IOException e) {
        return new ErrorMagaprod(Motivo.SIN_CONEXION, "No se llega al programa del ERP: "
                + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()), e);
    }

    private void exigirSesion() {
        if (usuario == null) {
            throw new ErrorMagaprod(Motivo.SESION, "No has entrado en el ERP");
        }
    }

    private void exigirExpedicion() {
        exigirSesion();
        if (expedicion == null) {
            throw new ErrorMagaprod(Motivo.DATOS, "Primero abre una expedición");
        }
    }

    private void exigirCaja() {
        exigirExpedicion();
        if (caja == null) {
            throw new ErrorMagaprod(Motivo.DATOS, "Primero abre una caja");
        }
    }

    /**
     * Ejecuta una operación que solo lee o navega; si la sesión del ERP se ha
     * perdido (página de entrada, página caducada), entra otra vez, reabre la
     * expedición y la caja que se tenían y la repite una vez.
     */
    private <T> T conRecuperacion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (ErrorMagaprod e) {
            if (e.getMotivo() != Motivo.SESION) {
                throw e;
            }
            recuperar();
            return operacion.get();
        }
    }

    private void recuperar() {
        Integer exp = expedicion;
        CajaAbierta abierta = caja;
        login(usuario, password);
        if (exp == null) {
            return;
        }
        irAEntrega();
        enviar(camposEntrega("btIniciExpedicio", "I.Exp."));
        exigir(PaginaMagaprod.SELECCION_EXPEDICION, "abrir la selección de expedición");
        enviar(List.of(new Campo("txExpedicio", Integer.toString(exp)), new Campo("Acceptar", "Acceptar")));
        if (abierta == null) {
            return;
        }
        if (pagina.es(PaginaMagaprod.ENTREGA)) {
            enviar(camposEntrega("btIniciCaixa", "I.Cai."));
        }
        exigir(PaginaMagaprod.CAJAS, "reabrir la caja");
        aceptarCaja(abierta.tipoId(), abierta.numero(), abierta.palet());
    }
}
