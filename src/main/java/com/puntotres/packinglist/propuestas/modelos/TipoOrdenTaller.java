package com.puntotres.packinglist.propuestas.modelos;

import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.lista;
import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.objeto;
import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.tipo;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.config.ClienteConfig;
import com.puntotres.packinglist.modelos.ModelosProperties;
import com.puntotres.packinglist.modelos.ModelosProperties.TipoCambio;
import com.puntotres.packinglist.modelos.persistence.Modificacion;
import com.puntotres.packinglist.modelos.persistence.TipoAdjunto;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.modelos.service.AdjuntoNuevo;
import com.puntotres.packinglist.modelos.service.Adjuntos;
import com.puntotres.packinglist.modelos.service.ColaTaller;
import com.puntotres.packinglist.modelos.service.Modificaciones;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.propuestas.ImagenesEntrada;
import com.puntotres.packinglist.propuestas.ProcesadorEntradas;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.Directo;
import com.puntotres.packinglist.propuestas.tipo.EsquemaJson;
import com.puntotres.packinglist.propuestas.tipo.Extra;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Una orden del despacho al taller (a Bachir) sobre un modelo: «cámbiale la
 * cremallera», «el asa dos centímetros más larga». Tiene dos caminos, los dos
 * decididos por el usuario:
 * <ul>
 * <li><b>La propuesta</b>: la IA copia el texto de la orden y propone un
 * título; Java identifica el modelo; el despacho la abre en {@code /app},
 * añade si quiere la nota de voz, elige el puesto en la cola y acepta. Es
 * entonces cuando existe la orden.</li>
 * <li><b>La directa</b> ({@link #directo}): sin IA y sin pasar por la bandeja.
 * Es la única escritura de todo el centro de propuestas que no espera a que
 * nadie pulse Aceptar, así que solo se hace cuando no hay nada que
 * interpretar: la frase clave la ha escrito la persona, el texto de la orden
 * es el suyo, literal, y en ese texto aparece la referencia de <b>un modelo y
 * solo uno</b>. Entra al final de la cola y nunca como urgente: una orden
 * mandada sin mirar no se cuela delante de las demás. Si cabe una duda, no se
 * envía y queda como propuesta, con el motivo a la vista.</li>
 * </ul>
 * El modelo de IA no decide de qué modelo se habla: copia cómo lo llama el
 * texto y Java lo busca por su referencia o su nombre de prototipo exactos.
 */
@Component
public class TipoOrdenTaller implements TipoPropuesta {

    public static final String CLAVE = "ORDEN_TALLER";

    private static final String PREFIJO_RESULTADO = "modificacion:";
    private static final int LARGO_TITULO = 200;
    private static final int LARGO_TITULO_DIRECTO = 120;
    /** Una referencia de menos caracteres que esto se confundiría con cualquier palabra del texto. */
    private static final int LARGO_MINIMO_REFERENCIA = 4;

    private final ModeloRepository modelos;
    private final CatalogoClientes clientes;
    private final Modificaciones modificaciones;
    private final ColaTaller cola;
    private final ModelosProperties props;
    private final ImagenesEntrada imagenes;
    private final QuienEs quienes;
    private final ReferenciasDeModelo referencias;

    public TipoOrdenTaller(ModeloRepository modelos, CatalogoClientes clientes, Modificaciones modificaciones,
                           ColaTaller cola, ModelosProperties props, ImagenesEntrada imagenes, QuienEs quienes,
                           ReferenciasDeModelo referencias) {
        this.referencias = referencias;
        this.modelos = modelos;
        this.clientes = clientes;
        this.modificaciones = modificaciones;
        this.cola = cola;
        this.props = props;
        this.imagenes = imagenes;
        this.quienes = quienes;
    }

    @Override
    public String clave() {
        return CLAVE;
    }

    @Override
    public String nombre() {
        return "Orden a Bachir";
    }

    @Override
    public List<String> palabrasClave() {
        return List.of("orden", "orden a bachir", "orden al taller", "orden para bachir", "modificacion",
                "modificacion a bachir", "bachir");
    }

    @Override
    public List<String> palabrasClaveDirectas() {
        return List.of("orden directa", "orden directa a bachir", "directa a bachir", "directo a bachir");
    }

    @Override
    public String descripcion() {
        return "Una ORDEN o modificación para el taller (Bachir) sobre un modelo que ya existe: alguien pide que "
                + "se cambie algo de un bolso, billetero o cinturón (medidas, costuras, fornituras, piel, forro). "
                + "No es la ficha de un artículo nuevo.";
    }

    @Override
    public String instrucciones() {
        return """
                Vas a leer un mensaje en el que alguien pide al taller de marroquinería (a Bachir) que cambie \
                algo en un modelo. Devuelve un elemento por cada orden distinta; lo normal es una. Si el mensaje \
                pide cambios en dos modelos distintos, son dos elementos.

                COPIA, NO INTERPRETES
                1. "texto": lo que hay que hacer, COPIADO de las palabras de quien lo pide. No lo resumas, no lo \
                completes, no lo traduzcas ni añadas pasos que no estén escritos. Quita solo saludos y firmas. Si \
                quien manda el mensaje escribe una indicación suya, esa indicación es la orden.
                2. "titulo": una frase corta (menos de 80 letras) que diga de qué va la orden, hecha con las \
                palabras del texto ("Cambiar la cremallera por una dorada").
                3. "modelo": cómo se nombra el modelo en el mensaje, tal cual y entero: su referencia (ULL027, \
                o ULL027.AL0103 si viene con la piel) o su nombre de prototipo (PROTO A). No lo adivines por una foto ni por el \
                contexto: si el mensaje no lo nombra, "".
                4. "cliente": la marca del modelo, solo si el mensaje la dice.
                5. "razones": las razones del cambio, ÚNICAMENTE de la lista admitida y solo las que el texto \
                diga con claridad. Si dudas, lista vacía: las elige la persona.
                6. En "documentos" pon los números de los documentos que acompañan a esa orden; si no hay \
                ninguno, lista vacía.
                7. "avisos": una frase corta por cada duda de LECTURA (no se entiende qué se pide, dos frases se \
                contradicen). Que no haya documentos, o que no se digan las razones, no son dudas. Si no hay \
                dudas, lista vacía.

                RAZONES ADMITIDAS (clave: significado)
                %s
                """.formatted(String.join("\n", razones().stream()
                .map(razon -> razon.clave() + ": " + razon.texto()).toList()));
    }

    @Override
    public String esquema() {
        ObjectNode elemento = objeto();
        ObjectNode propiedades = elemento.putObject("properties");
        propiedades.set("documentos", lista(tipo("integer")));
        for (String campo : List.of("cliente", "modelo", "titulo", "texto")) {
            propiedades.set(campo, tipo("string"));
        }
        ObjectNode razon = tipo("string");
        ArrayNode admitidas = razon.putArray("enum");
        razones().forEach(admitida -> admitidas.add(admitida.clave()));
        propiedades.set("razones", lista(razon));
        propiedades.set("avisos", lista(tipo("string")));
        return EsquemaJson.deElementos(elemento);
    }

    @Override
    public ObjectNode datosVacios() {
        ObjectNode datos = JsonNodeFactory.instance.objectNode();
        datos.putNull("modeloId");
        datos.put("modeloLeido", "").put("clienteLeido", "").put("titulo", "").put("texto", "");
        datos.putArray("razones");
        datos.put("urgente", false);
        datos.putNull("antesDe");
        datos.put("fechaObjetivo", "");
        return datos;
    }

    @Override
    public Casado casar(JsonNode elemento, ContextoEntrada contexto) {
        List<AvisoPropuesta> avisos = new ArrayList<>();
        ObjectNode datos = datosVacios();
        String modeloLeido = elemento.path("modelo").asText("").strip();
        String clienteLeido = elemento.path("cliente").asText("").strip();
        datos.put("modeloLeido", modeloLeido);
        datos.put("clienteLeido", clienteLeido);
        String texto = elemento.path("texto").asText("").strip();
        datos.put("texto", texto);
        String titulo = elemento.path("titulo").asText("").strip();
        datos.put("titulo", recortar(titulo.isEmpty() ? primeraLinea(texto) : titulo, LARGO_TITULO));
        Set<String> admitidas = new LinkedHashSet<>(razones().stream().map(TipoCambio::clave).toList());
        ArrayNode razones = datos.putArray("razones");
        for (JsonNode razon : elemento.path("razones")) {
            if (admitidas.contains(razon.asText())) {
                razones.add(razon.asText());
            }
        }

        List<Modelo> candidatos = llamados(modeloLeido, clienteLeido);
        Modelo modelo = candidatos.size() == 1 ? candidatos.get(0) : null;
        if (modelo != null) {
            datos.put("modeloId", modelo.getId());
        } else if (modeloLeido.isEmpty()) {
            avisos.add(revisar("modelo", "El mensaje no dice de qué modelo se habla: elígelo."));
        } else if (candidatos.isEmpty()) {
            avisos.add(revisar("modelo", "No hay ningún modelo que se llame exactamente «" + modeloLeido
                    + "»: elígelo."));
        } else {
            avisos.add(revisar("modelo", "Hay " + candidatos.size() + " modelos que se llaman «" + modeloLeido
                    + "» (" + String.join(", ", candidatos.stream().map(TipoOrdenTaller::describir).toList())
                    + "): elige cuál."));
        }
        if (datos.path("titulo").asText().isEmpty()) {
            avisos.add(revisar("titulo", "Falta el título de la orden: escríbelo."));
        }
        for (JsonNode duda : elemento.path("avisos")) {
            if (!duda.asText("").isBlank()) {
                avisos.add(revisar("", duda.asText().strip()));
            }
        }
        String de = modelo != null ? describir(modelo) : modeloLeido.isEmpty() ? "sin modelo" : modeloLeido;
        return new Casado(nombre() + " · " + de + (datos.path("titulo").asText().isEmpty() ? ""
                : " · " + datos.path("titulo").asText()), datos, avisos);
    }

    /** Un modelo que ya no existe (se fusionó, se borró) deja de estar elegido. */
    @Override
    public ObjectNode refrescar(ObjectNode datos) {
        Long modeloId = entero(datos, "modeloId");
        if (modeloId == null || modelos.existsById(modeloId)) {
            return datos;
        }
        ObjectNode vistos = datos.deepCopy();
        vistos.putNull("modeloId");
        return vistos;
    }

    /** En la pantalla del menú no hay formulario: se revisa en {@code /app}, con usuario. */
    @Override
    public String fragmento() {
        return "propuestas-app :: resumen";
    }

    @Override
    public Map<String, Object> modeloDeRevision(ObjectNode datos) {
        Map<String, Object> opciones = new LinkedHashMap<>();
        Long modeloId = entero(datos, "modeloId");
        Optional<Modelo> elegido = modeloId == null ? Optional.empty() : modelos.findById(modeloId);
        opciones.put("modelo", elegido.map(TipoOrdenTaller::opcion).orElse(null));
        opciones.put("candidatos", llamados(texto(datos, "modeloLeido"), texto(datos, "clienteLeido")).stream()
                .map(TipoOrdenTaller::opcion).toList());
        opciones.put("razones", razones().stream()
                .map(razon -> Map.of("clave", razon.clave(), "texto", razon.texto())).toList());
        List<Map<String, Object>> enCola = new ArrayList<>();
        int puesto = 1;
        for (Modificacion orden : cola.cola()) {
            enCola.add(Map.of("id", orden.getId(), "puesto", puesto++, "titulo", orden.getTitulo() == null ? ""
                    : orden.getTitulo()));
        }
        opciones.put("cola", enCola);
        List<Map<String, String>> resumen = new ArrayList<>();
        fila(resumen, "Modelo", elegido.map(TipoOrdenTaller::describir).orElse(texto(datos, "modeloLeido")));
        fila(resumen, "Título", texto(datos, "titulo"));
        fila(resumen, "Orden", texto(datos, "texto"));
        opciones.put("resumen", resumen);
        return opciones;
    }

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos) {
        throw new IllegalArgumentException("«" + nombre() + "» se acepta en la app de modelos, con tu usuario.");
    }

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos,
                          ContextoAceptar contexto) {
        UsuarioActual quien = quienes.actual(contexto == null ? null : contexto.quien());
        Long modeloId = entero(datos, "modeloId");
        if (modeloId == null) {
            throw new IllegalArgumentException("Elige el modelo de la orden.");
        }
        List<String> razones = new ArrayList<>();
        datos.path("razones").forEach(razon -> razones.add(razon.asText()));
        List<AdjuntoNuevo> adjuntos = adjuntosDe(documentos);
        for (Extra extra : contexto.extras()) {
            comprobarTamano(extra.nombre(), extra.bytes());
            adjuntos.add(new AdjuntoNuevo(TipoAdjunto.AUDIO, extra.nombre(), extra.mime(), extra.bytes(),
                    extra.duracionSeg()));
        }
        Modificacion orden = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId,
                razones.isEmpty() ? null : String.join(ModelosProperties.SEPARADOR_TIPOS, razones),
                texto(datos, "titulo"), texto(datos, "texto"), datos.path("urgente").asBoolean(false),
                entero(datos, "antesDe"), fecha(texto(datos, "fechaObjetivo")), adjuntos), quien);
        return PREFIJO_RESULTADO + orden.getId();
    }

    @Override
    public Directo directo(ContextoEntrada contexto, List<DocumentoEntrada> documentos, QuienAcepta quien) {
        String texto = contexto.instruccion() == null ? "" : contexto.instruccion().strip();
        if (texto.isEmpty()) {
            return Directo.no("debajo de la frase no hay ninguna orden escrita");
        }
        Optional<UsuarioActual> usuario = quienes.siPuede(quien == null ? null : quien.usuarioId());
        if (usuario.isEmpty()) {
            return Directo.no("solo un usuario activo del despacho puede mandar una orden directa");
        }
        List<Modelo> nombrados = nombradosEn(texto);
        if (nombrados.isEmpty()) {
            return Directo.no("en el texto no aparece la referencia de ningún modelo");
        }
        if (nombrados.size() > 1) {
            return Directo.no("el texto nombra más de un modelo (" + String.join(", ",
                    nombrados.stream().map(TipoOrdenTaller::describir).toList()) + ")");
        }
        Modelo modelo = nombrados.get(0);
        String titulo = recortar(primeraLinea(texto), LARGO_TITULO_DIRECTO);
        // Al final de la cola y sin urgencia: una orden mandada sin mirar no se cuela delante de las demás.
        Modificacion orden = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modelo.getId(),
                null, titulo, texto, false, null, null, adjuntosDe(documentos)), usuario.get());
        ObjectNode datos = datosVacios();
        datos.put("modeloId", modelo.getId());
        datos.put("modeloLeido", modelo.nombreVisible());
        datos.put("titulo", titulo);
        datos.put("texto", texto);
        return Directo.enviado(nombre() + " · " + describir(modelo) + " · " + titulo, datos,
                PREFIJO_RESULTADO + orden.getId());
    }

    @Override
    public String enlace(String resultado) {
        return "/app/modificaciones/" + resultado.substring(PREFIJO_RESULTADO.length());
    }

    @Override
    public boolean admiteFotos() {
        return false;
    }

    @Override
    public boolean exigeUsuario() {
        return true;
    }

    // --- De qué modelo se habla: lo decide Java ---

    /**
     * Los modelos que se llaman exactamente así (por su referencia o por su
     * nombre de prototipo), del cliente leído si lo hay y casa con el catálogo.
     */
    private List<Modelo> llamados(String leido, String clienteLeido) {
        String buscado = leido == null ? "" : leido.strip().toUpperCase(Locale.ROOT);
        if (buscado.isEmpty()) {
            return List.of();
        }
        Map<Long, Modelo> encontrados = new LinkedHashMap<>();
        referencias.conReferencia(buscado).forEach(modelo -> encontrados.put(modelo.getId(), modelo));
        modelos.findByNombrePrototipo(buscado).forEach(modelo -> encontrados.put(modelo.getId(), modelo));
        String cliente = claveDeCliente(clienteLeido);
        if (!cliente.isEmpty() && encontrados.values().stream().anyMatch(m -> cliente.equals(m.getCliente()))) {
            encontrados.values().removeIf(modelo -> !cliente.equals(modelo.getCliente()));
        }
        return List.copyOf(encontrados.values());
    }

    /**
     * Los modelos cuya <b>referencia</b> aparece escrita en el texto, como
     * palabra entera. Para el envío directo, donde nadie revisa, así que solo
     * cuenta lo inequívoco:
     * <ul>
     * <li>una referencia, entera o con la piel detrás ({@code ULL027.AL0103}),
     * nunca algo «parecido»;</li>
     * <li>con forma de referencia: cuatro caracteres o más y alguna letra y
     * alguna cifra. «100» (unidades) o «MINI» son palabras del texto aunque
     * algún modelo se llame así;</li>
     * <li><b>nunca el nombre de un prototipo</b>: «PROTO A» son dos palabras
     * corrientes («el asa del proto a 30 cm»). La orden a un prototipo sin
     * referencia va como propuesta, que la mira una persona.</li>
     * </ul>
     */
    private List<Modelo> nombradosEn(String texto) {
        Map<Long, Modelo> encontrados = new LinkedHashMap<>();
        Set<String> clientesNombrados = new LinkedHashSet<>();
        for (String trozo : texto.toUpperCase(Locale.ROOT).split("[^\\p{L}\\p{N}._/#-]+")) {
            // La puntuación de la frase se queda pegada al final de la palabra: «ULL027.» es ULL027.
            String palabra = trozo.replaceAll("^[._/#-]+|[._/#-]+$", "");
            if (clientes.getClientes().containsKey(palabra)) {
                clientesNombrados.add(palabra);
            }
            if (palabra.length() >= LARGO_MINIMO_REFERENCIA && palabra.chars().anyMatch(Character::isLetter)
                    && palabra.chars().anyMatch(Character::isDigit)) {
                referencias.conReferencia(palabra).forEach(modelo -> encontrados.put(modelo.getId(), modelo));
            }
        }
        // La MISMA referencia en dos clientes: si el texto nombra a uno de ellos, es el suyo. Dos modelos de
        // referencias distintas siguen siendo dos aunque se nombre a un cliente: «el F67008 lleva el cierre del
        // ULL027 de AMI» no es una orden sobre el ULL027.
        boolean laMisma = encontrados.values().stream().map(Modelo::getCodigo).distinct().count() == 1;
        if (encontrados.size() > 1 && laMisma && encontrados.values().stream()
                .anyMatch(modelo -> clientesNombrados.contains(modelo.getCliente()))) {
            encontrados.values().removeIf(modelo -> !clientesNombrados.contains(modelo.getCliente()));
        }
        return List.copyOf(encontrados.values());
    }

    private String claveDeCliente(String leido) {
        if (leido == null || leido.isBlank()) {
            return "";
        }
        String buscado = ClienteConfig.normalizar(leido);
        for (Map.Entry<String, ClienteConfig> cliente : clientes.getClientes().entrySet()) {
            String nombre = cliente.getValue().getNombre();
            if (cliente.getKey().equals(buscado) || (nombre != null && ClienteConfig.normalizar(nombre)
                    .equals(buscado))) {
                return cliente.getKey();
            }
        }
        return "";
    }

    // --- Adjuntos ---

    /** Los documentos de la entrada, como adjuntos de la orden: las imágenes como fotos, lo demás como documentos. */
    private List<AdjuntoNuevo> adjuntosDe(List<DocumentoEntrada> documentos) {
        List<AdjuntoNuevo> adjuntos = new ArrayList<>();
        for (DocumentoEntrada documento : documentos) {
            // Una foto pasa por el conversor (HEIC, orientación): el taller la ve en la tablet tal como se hizo.
            Optional<byte[]> jpeg = ProcesadorEntradas.esImagen(documento)
                    ? imagenes.jpegReducido(documento.getNombre(), documento.getContenido()) : Optional.empty();
            if (jpeg.isPresent()) {
                // El logo de una firma viaja con el correo como una imagen más: al taller no le dice nada.
                if (ladoMenor(jpeg.get()) >= ProcesadorEntradas.LADO_MINIMO_IMAGEN) {
                    adjuntos.add(new AdjuntoNuevo(TipoAdjunto.FOTO, sinExtension(documento.getNombre()) + ".jpg",
                            "image/jpeg", jpeg.get(), null));
                }
            } else {
                comprobarTamano(documento.getNombre(), documento.getContenido());
                adjuntos.add(new AdjuntoNuevo(TipoAdjunto.DOCUMENTO, documento.getNombre(), documento.getMime(),
                        documento.getContenido(), null));
            }
        }
        return adjuntos;
    }

    /** El lado más corto de una imagen ya convertida; 0 si no se deja leer. */
    private static int ladoMenor(byte[] jpeg) {
        try {
            java.awt.image.BufferedImage imagen = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(jpeg));
            return imagen == null ? 0 : Math.min(imagen.getWidth(), imagen.getHeight());
        } catch (java.io.IOException e) {
            return 0;
        }
    }

    private static void comprobarTamano(String nombre, byte[] bytes) {
        if (bytes != null && bytes.length > Adjuntos.MAX_BYTES) {
            throw new IllegalArgumentException("«" + nombre + "» pesa más de " + Adjuntos.MAX_BYTES / (1024 * 1024)
                    + " MB, que es lo que admite una orden: descarta la propuesta y manda la orden sin él.");
        }
    }

    // --- Piezas ---

    private List<TipoCambio> razones() {
        return props.tiposCambio() == null ? List.of() : props.tiposCambio();
    }

    private static Map<String, Object> opcion(Modelo modelo) {
        return Map.of("id", modelo.getId(), "texto", describir(modelo));
    }

    private static String describir(Modelo modelo) {
        return modelo.getCliente() + " " + modelo.nombreVisible()
                + (modelo.getNombre() == null || modelo.getNombre().isBlank() ? "" : " · " + modelo.getNombre());
    }

    private static void fila(List<Map<String, String>> filas, String etiqueta, String valor) {
        if (valor != null && !valor.isEmpty()) {
            filas.add(Map.of("etiqueta", etiqueta, "valor", valor));
        }
    }

    private static LocalDate fecha(String texto) {
        if (texto.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(texto);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha objetivo «" + texto + "» no es una fecha.", e);
        }
    }

    private static String primeraLinea(String texto) {
        return texto.lines().map(String::strip).filter(linea -> !linea.isEmpty()).findFirst().orElse("");
    }

    private static String recortar(String texto, int largo) {
        return texto.length() <= largo ? texto : texto.substring(0, largo - 1).stripTrailing() + "…";
    }

    private static String sinExtension(String nombre) {
        int punto = nombre == null ? -1 : nombre.lastIndexOf('.');
        return nombre == null ? "foto" : punto > 0 ? nombre.substring(0, punto) : nombre;
    }

    private static String texto(ObjectNode datos, String campo) {
        return datos.path(campo).asText("").strip();
    }

    private static Long entero(ObjectNode datos, String campo) {
        JsonNode nodo = datos.path(campo);
        if (nodo.isNumber()) {
            return nodo.asLong();
        }
        try {
            return nodo.isTextual() && !nodo.asText().isBlank() ? Long.valueOf(nodo.asText().strip()) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static AvisoPropuesta revisar(String campo, String texto) {
        return new AvisoPropuesta(campo, texto, true);
    }
}
