package com.puntotres.packinglist.service.expediciones;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

/**
 * Una página del programa de expediciones ya leída: qué formulario es, a dónde
 * se envía y qué datos trae.
 *
 * <p>El programa es Apache Wicket 1.x y no tiene API: cada pantalla es un
 * {@code <form>} cuya {@code action} lleva el nombre del formulario
 * ({@code ?wicket:interface=:7:entregaMaterialExpForm::IFormSubmitListener::}).
 * Ese nombre es lo que dice en qué pantalla se está; el número de delante es
 * la versión de la página y cambia en cada respuesta, así que siempre se envía
 * a la {@code action} de la última página leída.
 *
 * <p>Las tablas se leen por el texto de sus cabeceras y no por posición: la
 * tabla de la pantalla de entrega y la de la consulta «Caixes» traen caja y
 * palet en orden contrario.
 */
public final class PaginaMagaprod {

    public static final String LOGIN = "loginForm";
    public static final String MENU = "menuForm";
    public static final String ENTREGA = "entregaMaterialExpForm";
    public static final String SELECCION_EXPEDICION = "selExpedicioForm";
    public static final String CAJAS = "caixesForm";
    public static final String ENTRADA_ARTICULO = "entradaArticleForm";
    public static final String CONSULTA_ARTICULOS = "consultaArticlesForm";
    public static final String CONSULTA_ENTREGADAS = "consultaEntreguesForm";

    private static final Pattern NOMBRE_FORMULARIO = Pattern.compile(":(\\w+)::IFormSubmitListener");
    private static final Pattern ESTADO = Pattern.compile("EXPEDICI\\w*:(\\d+)\\s+CAIXA:(\\d+)\\s+PALET:(\\d+)");
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private final URI url;
    private final Document documento;
    private final Element form;

    private PaginaMagaprod(URI url, Document documento) {
        this.url = url;
        this.documento = documento;
        this.form = documento.selectFirst("form[action*=IFormSubmitListener]");
    }

    public static PaginaMagaprod leer(byte[] cuerpo, URI url) {
        return new PaginaMagaprod(url, Jsoup.parse(decodificar(cuerpo), url.toString()));
    }

    /**
     * La cabecera HTTP dice UTF-8 y la página dice ISO-8859-1, y las
     * descripciones del ERP llegan en Latin-1 ({@code Nº} como un solo byte
     * 0xBA). Se prueba UTF-8 estricto y, si no lo es, la página entera se lee
     * como windows-1252 (que contiene Latin-1).
     */
    static String decodificar(byte[] cuerpo) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(cuerpo))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(cuerpo, WINDOWS_1252);
        }
    }

    public URI url() {
        return url;
    }

    /** El nombre del formulario ({@link #ENTREGA}…), o {@code null} si la página no tiene ninguno (página caducada, error del servidor). */
    public String formulario() {
        if (form == null) {
            return null;
        }
        Matcher m = NOMBRE_FORMULARIO.matcher(form.attr("action"));
        return m.find() ? m.group(1) : null;
    }

    public boolean es(String nombreFormulario) {
        return nombreFormulario.equals(formulario());
    }

    /** A dónde se envía el formulario. */
    public URI accion() {
        if (form == null) {
            throw new IllegalStateException("La página no tiene formulario");
        }
        return resolver(form.attr("action"));
    }

    /**
     * El campo oculto que Wicket mete en cada formulario ({@code id20_hf_0}).
     * Su nombre cambia de una página a otra; se envía vacío, como el navegador.
     */
    public Optional<String> campoOculto() {
        if (form == null) {
            return Optional.empty();
        }
        Element oculto = form.selectFirst("input[type=hidden][name$=_hf_0]");
        return Optional.ofNullable(oculto).map(e -> e.attr("name"));
    }

    /** Los mensajes del panel de avisos de Wicket ({@code Codi de Barres Incorrecte}). */
    public List<String> mensajes() {
        List<String> mensajes = new ArrayList<>();
        for (Element li : documento.select("ul.feedbackPanel li")) {
            String texto = limpio(li.text());
            if (!texto.isEmpty()) {
                mensajes.add(texto);
            }
        }
        return mensajes;
    }

    /** Un enlace de Wicket por el nombre de su componente ({@code linkTornar}, {@code linkLogout}). */
    public Optional<URI> enlace(String componente) {
        Element a = documento.selectFirst("a[href*=:" + componente + "::]");
        return Optional.ofNullable(a).map(e -> resolver(e.attr("href")));
    }

    public Optional<EstadoExpedicion> estado() {
        Matcher m = ESTADO.matcher(documento.text());
        if (!m.find()) {
            return Optional.empty();
        }
        return Optional.of(new EstadoExpedicion(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3))));
    }

    public boolean casillaMarcada(String nombre) {
        Element casilla = documento.selectFirst("input[type=checkbox][name=" + nombre + "]");
        return casilla != null && casilla.hasAttr("checked");
    }

    /** El valor de un campo de texto, o {@code null} si no está. */
    public String valor(String nombre) {
        Element campo = documento.selectFirst("input[name=" + nombre + "]");
        return campo == null ? null : campo.attr("value").trim();
    }

    /** La pantalla «Entrada Caixes». */
    public FormularioCaja formularioCaja() {
        List<TipoCaja> tipos = new ArrayList<>();
        String propuesto = null;
        for (Element opcion : documento.select("select[name=cbTipusCaixa] option")) {
            tipos.add(TipoCaja.de(opcion.attr("value"), opcion.text()));
            if (opcion.hasAttr("selected")) {
                propuesto = opcion.attr("value");
            }
        }
        tipos.sort(TipoCaja.ORDEN);
        return new FormularioCaja(List.copyOf(tipos), propuesto, entero(valor("txtNumCaixa")),
                entero(valor("txtNumPalet")));
    }

    /** La pantalla «Entrada article»: código, descripción y cantidad propuesta. */
    public ArticuloConsultado articuloConsultado() {
        String descripcion = "";
        Element cantidad = documento.selectFirst("input[name=txQuantitat]");
        if (cantidad != null) {
            Element fila = cantidad.closest("tr");
            if (fila != null) {
                for (Element span : fila.select("span")) {
                    String texto = limpio(span.text());
                    if (!texto.isEmpty()) {
                        descripcion = texto;
                        break;
                    }
                }
            }
        }
        return new ArticuloConsultado(valor("txArticle"), descripcion, numero(valor("txQuantitat")),
                estado().orElse(null));
    }

    /** La consulta «Tots» o «Pend.»: Article, descripción, Qtt., Q.S. */
    public List<MaterialExpedicion> material() {
        List<MaterialExpedicion> material = new ArrayList<>();
        Tabla tabla = tabla();
        for (List<String> fila : tabla.filas) {
            material.add(new MaterialExpedicion(fila.get(tabla.columna("article")),
                    tabla.texto(fila, ""), numero(tabla.texto(fila, "qtt")), numero(tabla.texto(fila, "qs"))));
        }
        return material;
    }

    /**
     * Las líneas grabadas: de la consulta «Caixes» (con descripción) o de la
     * tabla de la pantalla de entrega (sin ella).
     */
    public List<LineaEntregada> lineas() {
        List<LineaEntregada> lineas = new ArrayList<>();
        Tabla tabla = tabla();
        boolean conDescripcion = tabla.cabeceras.contains("");
        for (List<String> fila : tabla.filas) {
            lineas.add(new LineaEntregada(fila.get(tabla.columna("article")),
                    conDescripcion ? tabla.texto(fila, "") : null, numero(tabla.texto(fila, "quant")),
                    entero(tabla.texto(fila, "caixa")), entero(tabla.texto(fila, "palet"))));
        }
        return lineas;
    }

    /** {@code 12,00} → 12.00. Vacío o ilegible → {@code null}. */
    static BigDecimal numero(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.replace('\u00a0', ' ').replace(" ", "");
        if (limpio.contains(",")) {
            limpio = limpio.replace(".", "").replace(',', '.');
        }
        if (!limpio.matches("-?\\d+(\\.\\d+)?")) {
            return null;
        }
        return new BigDecimal(limpio);
    }

    static Integer entero(String texto) {
        BigDecimal n = numero(texto);
        if (n == null) {
            return null;
        }
        try {
            return n.intValueExact();
        } catch (ArithmeticException e) {
            return null;
        }
    }

    private URI resolver(String href) {
        return resolver(url, href);
    }

    /**
     * Las action, los href y las redirecciones de Wicket son a menudo solo una
     * query ({@code ?wicket:...}): van sobre la ruta de la página actual. Se
     * resuelve a mano porque {@link URI#resolve} sigue la RFC 2396 con las
     * referencias de solo query y se comería el último tramo de la ruta.
     */
    static URI resolver(URI base, String href) {
        if (href.startsWith("?")) {
            String texto = base.toString();
            int q = texto.indexOf('?');
            return URI.create((q >= 0 ? texto.substring(0, q) : texto) + href);
        }
        return base.resolve(href);
    }

    private Tabla tabla() {
        Element cabecera = documento.selectFirst("tr:has(> th)");
        if (cabecera == null) {
            return new Tabla(List.of(), List.of());
        }
        List<String> cabeceras = new ArrayList<>();
        for (Element th : cabecera.select("> th")) {
            cabeceras.add(clave(th.text()));
        }
        List<List<String>> filas = new ArrayList<>();
        Element fila = cabecera.nextElementSibling();
        for (; fila != null; fila = fila.nextElementSibling()) {
            Elements celdas = fila.select("> td");
            if (celdas.size() != cabeceras.size() || !fila.select("a, input").isEmpty()) {
                continue;
            }
            List<String> textos = new ArrayList<>();
            for (Element td : celdas) {
                textos.add(limpio(td.text()));
            }
            if (!textos.get(0).isEmpty()) {
                filas.add(textos);
            }
        }
        return new Tabla(cabeceras, filas);
    }

    /** {@code Q.S.} → {@code qs}, {@code Tip\nC.} → {@code tipc}. */
    private static String clave(String cabecera) {
        String sinAcentos = Normalizer.normalize(cabecera, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinAcentos.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private static String limpio(String texto) {
        return texto.replace('\u00a0', ' ').trim().replaceAll("\\s+", " ");
    }

    private record Tabla(List<String> cabeceras, List<List<String>> filas) {

        int columna(String clave) {
            int i = cabeceras.indexOf(clave);
            if (i < 0) {
                throw new ErrorMagaprod(ErrorMagaprod.Motivo.SESION,
                        "L'ERP ha contestat una taula sense la columna «" + clave + "»: " + cabeceras);
            }
            return i;
        }

        String texto(List<String> fila, String clave) {
            int i = cabeceras.indexOf(clave);
            return i < 0 ? null : fila.get(i);
        }
    }
}
