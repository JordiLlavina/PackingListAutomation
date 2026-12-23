package com.puntotres.packinglist.propuestas.modelos;

import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.enumerado;
import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.lista;
import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.objeto;
import static com.puntotres.packinglist.propuestas.tipo.EsquemaJson.tipo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.config.ClienteConfig;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.modelos.service.Documentos;
import com.puntotres.packinglist.modelos.service.Modelos;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.Etapa;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.persistence.ResumenTemporada;
import com.puntotres.packinglist.persistence.TipoArticulo;
import com.puntotres.packinglist.propuestas.ProcesadorEntradas;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Lo común de los dos tipos que dan de alta un modelo en la app de modelos a
 * partir de su ficha técnica: el {@link TipoPrototipo} (nace sin referencia
 * del cliente, se conoce por su nombre de prototipo y su temporada) y el
 * {@link TipoModeloNuevo} (ya trae referencia). Son dos tipos y no uno con una
 * casilla para que cada uno tenga su fila en los ajustes de la IA, con su
 * modelo, su coste y sus instrucciones a la vista.
 *
 * El reparto es el de siempre: el modelo LEE y copia texto; Java decide
 * <ul>
 * <li><b>qué cliente es</b>: solo la clave o el nombre exactos del catálogo.
 * «Ami Paris» no es AMI por parecerse: queda sin elegir, con lo leído al lado;</li>
 * <li><b>qué temporada</b>: solo una guardada de ese cliente y con ese nombre;</li>
 * <li><b>si el modelo ya existe</b>: cliente + referencia, o cliente + nombre
 * de prototipo + temporada. Si existe, aceptar no da de alta otro: le
 * añade la ficha técnica y las fotos elegidas y le guarda lo que la persona
 * haya cambiado de su nombre, su tipo o su etapa (que parten de lo que ya
 * tiene: aceptar sin tocar nada no le cambia nada más).</li>
 * </ul>
 * Aceptar pasa por {@link Modelos#darDeAlta}, con sus reglas, y a nombre de
 * quien acepta cuando se sabe: en {@code /app} y por el MCP, con su usuario; en
 * la pantalla del menú ({@code /propuestas}), que no tiene login, sin usuario
 * (cuando llegue el login de Microsoft, con el de la sesión). La piel y el color que diga la ficha se enseñan pero no se guardan:
 * un modelo no tiene dónde (la piel es de cada artículo y cambia entre la
 * muestra y la producción); quedan en la propuesta y en el PDF.
 */
abstract class TipoModelo implements TipoPropuesta {

    private static final String PREFIJO_RESULTADO = "modelo:";

    private final CatalogoClientes clientes;
    private final ArchivoTemporadas temporadas;
    private final ModeloRepository modelos;
    private final Modelos servicio;
    private final Documentos documentosDeModelo;
    private final QuienEs quienes;
    private final ReferenciasDeModelo referencias;

    protected TipoModelo(CatalogoClientes clientes, ArchivoTemporadas temporadas, ModeloRepository modelos,
                         Modelos servicio, Documentos documentosDeModelo, QuienEs quienes,
                         ReferenciasDeModelo referencias) {
        this.referencias = referencias;
        this.clientes = clientes;
        this.temporadas = temporadas;
        this.modelos = modelos;
        this.servicio = servicio;
        this.documentosDeModelo = documentosDeModelo;
        this.quienes = quienes;
    }

    /** La etapa con la que nace si la persona no dice otra. */
    protected abstract Etapa etapaDePartida();

    /** Si puede nacer sin referencia del cliente, solo con su nombre de prototipo y su temporada. */
    protected abstract boolean admiteSinReferencia();

    /** Lo que distingue a este tipo en las instrucciones al modelo. */
    protected abstract String queEs();

    @Override
    public String instrucciones() {
        return """
                Vas a leer la ficha técnica de un artículo de marroquinería (un bolso, un billetero, un cinturón) \
                que un cliente manda al fabricante. %s Devuelve un elemento por cada artículo distinto; lo normal \
                es uno.

                COPIA, NO INTERPRETES
                1. Copia cada dato tal como viene escrito. Si un dato no está, deja "". Nunca rellenes un hueco \
                con lo que sería habitual.
                2. "cliente": la marca para la que se fabrica, tal como aparece en el documento o en la \
                indicación de quien lo manda ("para AMI"). No es el fabricante ni quien reenvía el correo.
                3. "referencia": el código del artículo en el cliente, tal como viene y entero (por ejemplo \
                ULL027, o ULL027.AL0103 si lleva la piel detrás), solo si el documento lo trae. No lo confundas \
                con el nombre.
                4. "nombrePrototipo": cómo llama el cliente al prototipo cuando todavía no tiene referencia \
                ("PROTO A", "BAG 3"). Si ya trae referencia y no hay otro nombre de prototipo, "".
                5. "nombre": el nombre comercial del artículo, si lo tiene ("Paris Paris bag").
                6. "temporada": la temporada tal como viene ("SS27", "FALL 26", "H26"), del documento o de la \
                indicación de quien lo manda. No la traduzcas ni la completes.
                7. "tipoArticulo": CINTURON solo si el documento dice que es un cinturón; BOLSO si dice que es un \
                bolso, un billetero u otra pieza de marroquinería; "" si no lo dice.
                8. "piel" y "color": el material principal y el color, tal como vienen.
                9. "comentarios": un RESUMEN de por qué llega este documento —la razón— con una explicación \
                breve de lo que pide, en una o dos frases, sin traducir: en el idioma en que viene. Por ejemplo: \
                "Modifs 02/12/26. Corps +30%% plus grand. Baisser de 1 cm l'enchappe côté, en proportion avec les \
                nouvelles dimensions". NO copies la lista de materiales, fornituras, forros ni medidas de la ficha: \
                solo lo que explica el motivo del documento (una modificación, una fecha, un cambio de tamaño). Si el \
                documento no dice ningún motivo, "".
                10. En "documentos" pon los números de los documentos de los que sale ese elemento. Si los datos \
                salen del texto del mensaje y no de un documento, deja la lista vacía.
                11. "avisos": una frase corta por cada duda de LECTURA (un dato borroso, dos que se contradicen). \
                Que no haya documento adjunto, o el idioma del mensaje, no son dudas. Si no hay dudas, lista vacía.
                """.formatted(queEs());
    }

    @Override
    public String esquema() {
        ObjectNode elemento = objeto();
        ObjectNode propiedades = elemento.putObject("properties");
        propiedades.set("documentos", lista(tipo("integer")));
        for (String campo : List.of("cliente", "referencia", "nombrePrototipo", "nombre", "temporada")) {
            propiedades.set(campo, tipo("string"));
        }
        propiedades.set("tipoArticulo", enumerado(Arrays.stream(TipoArticulo.values()).map(Enum::name).toList()));
        for (String campo : List.of("piel", "color", "comentarios")) {
            propiedades.set(campo, tipo("string"));
        }
        propiedades.set("avisos", lista(tipo("string")));
        return com.puntotres.packinglist.propuestas.tipo.EsquemaJson.deElementos(elemento);
    }

    @Override
    public ObjectNode datosVacios() {
        ObjectNode datos = JsonNodeFactory.instance.objectNode();
        for (String campo : List.of("cliente", "clienteLeido", "referencia", "nombrePrototipo", "nombre",
                "temporadaLeida", "tipoArticulo", "piel", "color", "comentarios")) {
            datos.put(campo, "");
        }
        datos.putNull("temporadaId");
        datos.put("etapa", etapaDePartida().name());
        datos.putNull("modeloId");
        return datos;
    }

    @Override
    public Casado casar(JsonNode elemento, ContextoEntrada contexto) {
        List<AvisoPropuesta> avisos = new ArrayList<>();
        ObjectNode datos = datosVacios();
        String clienteLeido = elemento.path("cliente").asText("").strip();
        String cliente = claveDeCliente(clienteLeido);
        datos.put("clienteLeido", clienteLeido);
        datos.put("cliente", cliente);
        if (cliente.isEmpty()) {
            avisos.add(revisar("cliente", clienteLeido.isEmpty() ? "El documento no dice el cliente: elígelo."
                    : "No hay ningún cliente que se llame exactamente «" + clienteLeido + "»: elígelo."));
        }
        String referenciaLeida = mayusculas(elemento.path("referencia").asText(""));
        String referencia = referencias.modeloDe(cliente, referenciaLeida);
        if (!referencia.equals(referenciaLeida)) {
            avisos.add(new AvisoPropuesta("referencia", "La ficha da la referencia «" + referenciaLeida
                    + "», que lleva la piel dentro: el modelo es " + referencia + ".", false));
        }
        String prototipo = mayusculas(elemento.path("nombrePrototipo").asText(""));
        datos.put("referencia", referencia);
        datos.put("nombrePrototipo", prototipo);
        datos.put("nombre", elemento.path("nombre").asText("").strip());

        String temporadaLeida = elemento.path("temporada").asText("").strip();
        datos.put("temporadaLeida", temporadaLeida);
        Long temporadaId = cliente.isEmpty() ? null : temporadaDe(cliente, temporadaLeida).orElse(null);
        if (temporadaId != null) {
            datos.put("temporadaId", temporadaId);
        } else if (referencia.isEmpty() || !temporadaLeida.isEmpty()) {
            // Un modelo con referencia puede nacer sin temporada; un prototipo no, y una leída que no casa se dice.
            avisos.add(revisar("temporada", temporadaLeida.isEmpty() ? "El documento no dice la temporada: elígela."
                    : "No hay ninguna temporada guardada de ese cliente que se llame «" + temporadaLeida
                            + "»: elígela, o créala aquí mismo (vacía, sin excels)."));
        }

        String tipoArticulo = elemento.path("tipoArticulo").asText("");
        datos.put("tipoArticulo", esTipoDeArticulo(tipoArticulo) ? tipoArticulo
                : referencia.isEmpty() ? "" : TipoArticulo.porReferencia(referencia).name());
        datos.put("piel", elemento.path("piel").asText("").strip());
        datos.put("color", elemento.path("color").asText("").strip());
        datos.put("comentarios", elemento.path("comentarios").asText("").strip());

        if (referencia.isEmpty() && !admiteSinReferencia()) {
            avisos.add(revisar("referencia", "El documento no trae la referencia del cliente: escríbela, o cambia "
                    + "el tipo a Prototipo si todavía no la tiene."));
        }
        if (referencia.isEmpty() && prototipo.isEmpty() && admiteSinReferencia()) {
            avisos.add(revisar("nombrePrototipo", "El documento no dice cómo se llama el prototipo: escríbelo."));
        }
        for (JsonNode duda : elemento.path("avisos")) {
            if (!duda.asText("").isBlank()) {
                avisos.add(revisar("", duda.asText().strip()));
            }
        }

        Optional<Modelo> existente = existente(cliente, referencia, prototipo, temporadaId);
        // Que ya existe no va como aviso: lo dicen el título y la pantalla, que lo vuelve a mirar al abrirse
        // (modeloDeRevision). Un aviso guardado seguiría diciéndolo aunque el modelo se hubiera borrado.
        existente.ifPresent(modelo -> conLoDelExistente(datos, modelo, esTipoDeArticulo(tipoArticulo)));
        String como = !referencia.isEmpty() ? referencia : !prototipo.isEmpty() ? prototipo
                : !datos.path("nombre").asText().isEmpty() ? datos.path("nombre").asText() : "sin nombre";
        return new Casado(nombre() + " · " + (cliente.isEmpty() ? "" : cliente + " ") + como
                + (existente.isPresent() ? " (ya existe)" : ""), datos, avisos);
    }

    /**
     * Si entretanto alguien ha dado de alta ese modelo (o lo ha borrado), la propuesta lo dice al abrirla. Cuando
     * pasa a ser otro modelo, la etapa (y el nombre y el tipo que no dijera la ficha) pasan a ser los suyos: al
     * aceptar se guardan, y la etapa de partida de una propuesta bajaría a Prototipo uno que ya está en producción.
     */
    @Override
    public ObjectNode refrescar(ObjectNode datos) {
        ObjectNode vistos = datos.deepCopy();
        Long antes = entero(datos, "modeloId");
        Optional<Modelo> existente = existente(texto(datos, "cliente"), referenciaDe(datos),
                mayusculas(texto(datos, "nombrePrototipo")), entero(datos, "temporadaId"));
        if (existente.isPresent()) {
            if (!existente.get().getId().equals(antes)) {
                conLoDelExistente(vistos, existente.get(), false);
            }
        } else {
            vistos.putNull("modeloId");
            if (antes != null) {
                vistos.put("etapa", etapaDePartida().name());
            }
        }
        return vistos;
    }

    /**
     * Lo que se guarda al aceptar sobre un modelo que ya existe parte de lo que ya tiene: su etapa siempre (la
     * ficha no la dice), y su nombre y su tipo si la ficha no dice otros. Así aceptar sin tocar nada no le cambia
     * nada más que añadirle la ficha y las fotos.
     */
    private static void conLoDelExistente(ObjectNode datos, Modelo modelo, boolean tipoLeido) {
        datos.put("modeloId", modelo.getId());
        if (modelo.getEtapa() != null) {
            datos.put("etapa", modelo.getEtapa().name());
        }
        if (texto(datos, "nombre").isEmpty() && modelo.getNombre() != null) {
            datos.put("nombre", modelo.getNombre());
        }
        if (!tipoLeido && modelo.getTipo() != null) {
            datos.put("tipoArticulo", modelo.getTipo().name());
        }
    }

    /** El formulario del modelo entero, como el de {@code /app}: en la pantalla del menú se acepta sin usuario. */
    @Override
    public String fragmento() {
        return "propuestas-modelo :: formulario";
    }

    @Override
    public Map<String, Object> modeloDeRevision(ObjectNode datos) {
        Map<String, Object> opciones = new LinkedHashMap<>();
        opciones.put("clientes", clientes.getClientes().entrySet().stream()
                .map(cliente -> Map.of("clave", cliente.getKey(), "nombre", nombreDe(cliente.getKey(),
                        cliente.getValue())))
                .toList());
        opciones.put("temporadas", temporadas.todas().stream().filter(ResumenTemporada::activa)
                .map(temporada -> Map.<String, Object>of("id", temporada.id(), "cliente", temporada.cliente(),
                        "temporada", temporada.temporada()))
                .toList());
        opciones.put("tiposArticulo", List.of(Map.of("clave", TipoArticulo.BOLSO.name(), "texto", "Bolso"),
                Map.of("clave", TipoArticulo.CINTURON.name(), "texto", "Cinturón")));
        opciones.put("etapas", Arrays.stream(Etapa.values())
                .map(etapa -> Map.of("clave", etapa.name(), "texto", etapa.texto())).toList());
        Long modeloId = entero(datos, "modeloId");
        opciones.put("existente", modeloId == null ? null : modelos.findById(modeloId)
                .map(TipoModelo::existenteParaEnsenar).orElse(null));
        String referencia = referenciaDe(datos);
        opciones.put("asignaReferencia", modeloId == null || referencia.isEmpty() ? null
                : modelos.findById(modeloId).filter(modelo -> modelo.getCodigo() == null).map(modelo -> referencia)
                        .orElse(null));
        opciones.put("resumen", resumen(datos));
        opciones.put("form", formulario(datos));
        return opciones;
    }

    /** El modelo que ya existe, con lo que tiene ahora: la pantalla lo pone en el formulario si cambia al corregir la identidad. */
    private static Map<String, Object> existenteParaEnsenar(Modelo modelo) {
        Map<String, Object> existente = new LinkedHashMap<>();
        existente.put("id", modelo.getId());
        existente.put("texto", describir(modelo));
        existente.put("nombre", modelo.getNombre());
        existente.put("tipoArticulo", modelo.getTipo() == null ? null : modelo.getTipo().name());
        existente.put("etapa", modelo.getEtapa() == null ? null : modelo.getEtapa().name());
        return existente;
    }

    /**
     * Los datos en textos sueltos, para el formulario de Thymeleaf de la pantalla del menú (un {@code ObjectNode}
     * no se lee bien desde la plantilla). La temporada y el modelo van como texto de su id, o vacíos.
     */
    private static Map<String, String> formulario(ObjectNode datos) {
        Map<String, String> form = new LinkedHashMap<>();
        for (String campo : List.of("cliente", "clienteLeido", "referencia", "nombrePrototipo", "nombre",
                "tipoArticulo", "etapa", "temporadaLeida", "piel", "color", "comentarios")) {
            form.put(campo, texto(datos, campo));
        }
        Long temporadaId = entero(datos, "temporadaId");
        Long modeloId = entero(datos, "modeloId");
        form.put("temporadaId", temporadaId == null ? "" : temporadaId.toString());
        form.put("modeloId", modeloId == null ? "" : modeloId.toString());
        return form;
    }

    /** Lo leído, en filas de etiqueta y valor, para enseñarlo donde no hay formulario. */
    private List<Map<String, String>> resumen(ObjectNode datos) {
        List<Map<String, String>> filas = new ArrayList<>();
        fila(filas, "Cliente", !texto(datos, "cliente").isEmpty() ? texto(datos, "cliente")
                : texto(datos, "clienteLeido"));
        fila(filas, "Referencia", texto(datos, "referencia"));
        fila(filas, "Nombre de prototipo", texto(datos, "nombrePrototipo"));
        fila(filas, "Nombre", texto(datos, "nombre"));
        fila(filas, "Temporada", texto(datos, "temporadaLeida"));
        fila(filas, "Piel", texto(datos, "piel"));
        fila(filas, "Color", texto(datos, "color"));
        fila(filas, "Comentarios", texto(datos, "comentarios"));
        return filas;
    }

    private static void fila(List<Map<String, String>> filas, String etiqueta, String valor) {
        if (!valor.isEmpty()) {
            filas.add(Map.of("etiqueta", etiqueta, "valor", valor));
        }
    }

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos) {
        throw new IllegalArgumentException("«" + nombre() + "» se acepta en la app de modelos, con tu usuario.");
    }

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos,
                          ContextoAceptar contexto) {
        UsuarioActual quien = quienes.siSeSabe(contexto == null ? null : contexto.quien());
        String cliente = texto(datos, "cliente");
        if (cliente.isEmpty()) {
            throw new IllegalArgumentException("Elige el cliente.");
        }
        String referencia = referenciaDe(datos);
        String prototipo = mayusculas(texto(datos, "nombrePrototipo"));
        Long temporadaId = entero(datos, "temporadaId");
        Long previsto = entero(datos, "modeloId");
        Optional<Modelo> existente = existente(cliente, referencia, prototipo, temporadaId);
        Long modeloId;
        if (existente.isPresent()) {
            if (!existente.get().getId().equals(previsto)) {
                // Lo ha dado de alta alguien entre abrir y aceptar, o la persona ha corregido la referencia y ha
                // ido a dar con otro: que lo vea antes de añadirle nada.
                throw new IllegalStateException("Con esos datos ya existe " + describir(existente.get())
                        + ": al aceptar solo se le añadirán la ficha técnica y las fotos. Revísalo y acepta otra vez.");
            }
            modeloId = existente.get().getId();
            if (existente.get().getCodigo() == null && !referencia.isEmpty()) {
                // El prototipo de siempre, que por fin tiene referencia: se le asigna, no se da de alta otro.
                servicio.asignarReferencia(modeloId, referencia, false, quien);
            }
            corregirExistente(existente.get(), datos, quien);
        } else {
            if (previsto != null) {
                throw new IllegalStateException("Con esos datos ya no es el modelo que existía: se dará de alta "
                        + "como nuevo. Revísalo y acepta otra vez.");
            }
            if (referencia.isEmpty() && !admiteSinReferencia()) {
                throw new IllegalArgumentException("Falta la referencia del cliente (si todavía no la tiene, es un "
                        + "prototipo).");
            }
            modeloId = servicio.darDeAlta(new Modelos.AltaManual(cliente, temporadaId,
                    referencia.isEmpty() ? null : referencia, prototipo.isEmpty() ? null : prototipo,
                    texto(datos, "nombre"), tipoDeArticulo(texto(datos, "tipoArticulo")), etapa(datos)), quien)
                    .getId();
        }
        for (DocumentoEntrada documento : documentos) {
            // Las imágenes sueltas no son documentos del modelo: entran como fotos, y solo las elegidas.
            if (!ProcesadorEntradas.esImagen(documento)) {
                documentosDeModelo.guardar(modeloId, documento.getNombre(), documento.getMime(),
                        documento.getContenido(), quien);
            }
        }
        if (!fotos.isEmpty()) {
            try {
                servicio.subirFotos(modeloId, fotos.stream()
                        .map(foto -> new Modelos.FotoSubida(foto.nombre(), foto.jpeg())).toList());
            } catch (IOException e) {
                throw new IllegalArgumentException("No se ha podido guardar una de las fotos elegidas.", e);
            }
        }
        return PREFIJO_RESULTADO + modeloId;
    }

    /**
     * Lo que la persona ha cambiado de un modelo que ya existe: el nombre (uno en blanco no borra el que tiene),
     * el tipo y la etapa. La etapa cambia con su apunte en la línea de tiempo, como cuando se cambia a mano.
     */
    private void corregirExistente(Modelo modelo, ObjectNode datos, UsuarioActual quien) {
        String nombre = texto(datos, "nombre");
        TipoArticulo tipo = tipoDeArticulo(texto(datos, "tipoArticulo"));
        boolean otroNombre = !nombre.isEmpty() && !nombre.equals(modelo.getNombre());
        boolean otroTipo = tipo != null && tipo != modelo.getTipo();
        if (otroNombre || otroTipo) {
            servicio.editar(modelo.getId(), otroNombre ? nombre : null, otroTipo ? tipo : null);
        }
        etapaElegida(datos).filter(etapa -> etapa != modelo.getEtapa())
                .ifPresent(etapa -> servicio.cambiarEtapa(modelo.getId(), etapa, "Propuesta de la IA", quien));
    }

    @Override
    public String enlace(String resultado) {
        return "/app/modelos/" + resultado.substring(PREFIJO_RESULTADO.length());
    }

    @Override
    public boolean admiteFotos() {
        return true;
    }

    @Override
    public boolean exigeUsuario() {
        return true;
    }

    /** Desde diciembre de 2026 también se acepta en {@code /propuestas}, sin usuario (decisión del usuario). */
    @Override
    public boolean aceptaSinUsuario() {
        return true;
    }

    @Override
    public boolean fotosDePaginas() {
        return true;
    }

    // --- Lo que decide Java ---

    /** La clave del cliente cuyo nombre o clave ES lo leído; vacío si ninguno. Parecerse no cuenta. */
    private String claveDeCliente(String leido) {
        if (leido.isBlank()) {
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

    /** La temporada guardada y activa de ese cliente que se llama así, sin mirar mayúsculas ni espacios. */
    private Optional<Long> temporadaDe(String cliente, String leida) {
        String buscada = compacto(leida);
        if (buscada.isEmpty()) {
            return Optional.empty();
        }
        return temporadas.activasDe(cliente).stream()
                .filter(temporada -> compacto(temporada.temporada()).equals(buscada))
                .map(ResumenTemporada::id).findFirst();
    }

    /**
     * El modelo que ya es este: por su referencia; por su nombre de prototipo en esa temporada; o —el ciclo de
     * vida normal— el prototipo sin referencia que se llama así, cuando la ficha trae por fin la definitiva. En
     * ese último caso tiene que haber uno y solo uno: «PROTO A» se repite entre temporadas.
     */
    private Optional<Modelo> existente(String cliente, String referencia, String prototipo, Long temporadaId) {
        if (cliente == null || cliente.isEmpty()) {
            return Optional.empty();
        }
        if (!referencia.isEmpty()) {
            Optional<Modelo> porReferencia = modelos.findByClienteAndCodigo(cliente, referencia);
            if (porReferencia.isPresent() || prototipo.isEmpty()) {
                return porReferencia;
            }
            List<Modelo> sinReferencia = modelos.findByNombrePrototipo(prototipo).stream()
                    .filter(modelo -> cliente.equals(modelo.getCliente()) && modelo.getCodigo() == null)
                    .filter(modelo -> temporadaId == null || temporadaId.equals(modelo.getTemporadaAltaId()))
                    .toList();
            return sinReferencia.size() == 1 ? Optional.of(sinReferencia.get(0)) : Optional.empty();
        }
        if (!prototipo.isEmpty() && temporadaId != null) {
            return modelos.findByClienteAndNombrePrototipoAndTemporadaAltaId(cliente, prototipo, temporadaId);
        }
        return Optional.empty();
    }

    /** La referencia del modelo que hay en el formulario: sin la piel, aunque la persona la haya tecleado entera. */
    private String referenciaDe(ObjectNode datos) {
        return referencias.modeloDe(texto(datos, "cliente"), mayusculas(texto(datos, "referencia")));
    }

    private static String describir(Modelo modelo) {
        return modelo.getCliente() + " " + modelo.nombreVisible()
                + (modelo.getNombre() == null || modelo.getNombre().isBlank() ? "" : " · " + modelo.getNombre());
    }

    private Etapa etapa(ObjectNode datos) {
        return etapaElegida(datos).orElse(etapaDePartida());
    }

    private static Optional<Etapa> etapaElegida(ObjectNode datos) {
        String clave = texto(datos, "etapa");
        return Arrays.stream(Etapa.values()).filter(etapa -> etapa.name().equals(clave)).findFirst();
    }

    private static boolean esTipoDeArticulo(String clave) {
        return Arrays.stream(TipoArticulo.values()).anyMatch(tipo -> tipo.name().equals(clave));
    }

    private static TipoArticulo tipoDeArticulo(String clave) {
        return esTipoDeArticulo(clave) ? TipoArticulo.valueOf(clave) : null;
    }

    private static String nombreDe(String clave, ClienteConfig cliente) {
        return cliente.getNombre() == null || cliente.getNombre().isBlank() ? clave : cliente.getNombre();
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

    private static String mayusculas(String texto) {
        return texto == null ? "" : texto.strip().toUpperCase(Locale.ROOT);
    }

    private static String compacto(String texto) {
        return texto == null ? "" : texto.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private static AvisoPropuesta revisar(String campo, String texto) {
        return new AvisoPropuesta(campo, texto, true);
    }
}
