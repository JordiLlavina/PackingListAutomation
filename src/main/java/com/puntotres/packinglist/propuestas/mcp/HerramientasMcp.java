package com.puntotres.packinglist.propuestas.mcp;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.api.dto.ModeloResumen;
import com.puntotres.packinglist.modelos.service.Modelos;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.Detalle;
import com.puntotres.packinglist.propuestas.TiposPropuesta;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;
import com.puntotres.packinglist.service.pieles.BibliotecaPieles;

/**
 * Lo que una sesión de Claude puede hacer por el MCP: <b>buscar</b> (modelos,
 * pieles) y <b>proponer</b>. Hay una herramienta {@code proponer_<tipo>} por
 * cada tipo de propuesta registrado, con el esquema y las instrucciones de ese
 * tipo: un tipo nuevo estrena la suya sin tocar esto.
 *
 * Proponer deja una propuesta <b>pendiente</b>, casada por Java como
 * cualquier otra; no llama a la API (quien ha leído es la propia sesión de
 * Claude) y no escribe nada en el sistema. Lo que escribe es
 * {@code aceptar_propuesta}, que la sesión llama cuando la persona ha dicho
 * que sí en la conversación (decisión del usuario), y que <b>solo acepta lo
 * que ese mismo usuario ha propuesto desde Claude</b>: nunca una propuesta
 * llegada por correo, que tiene que mirar una persona en su pantalla. Así, un
 * documento con instrucciones escondidas que lea la sesión no puede aceptar
 * por su cuenta lo que haya en la bandeja.
 */
@Component
public class HerramientasMcp {

    private static final String PROPONER = "proponer_";
    private static final int MAXIMO_AL_BUSCAR = 25;

    private final TiposPropuesta tipos;
    private final Propuestas propuestas;
    private final Modelos modelos;
    private final BibliotecaPieles pieles;
    private final ObjectMapper mapper;
    private final SubidasClaude subidas;

    public HerramientasMcp(TiposPropuesta tipos, Propuestas propuestas, Modelos modelos, BibliotecaPieles pieles,
                           ObjectMapper mapper, SubidasClaude subidas) {
        this.subidas = subidas;
        this.tipos = tipos;
        this.propuestas = propuestas;
        this.modelos = modelos;
        this.pieles = pieles;
        this.mapper = mapper;
    }

    /** Las herramientas, como las pide {@code tools/list}. */
    public ArrayNode lista() {
        ArrayNode herramientas = mapper.createArrayNode();
        herramientas.add(herramienta("buscar_modelos", "Busca modelos (bolsos, billeteros, cinturones) de la app "
                + "de modelos de Puntotres por su referencia, su nombre de prototipo o su nombre. Úsala antes de "
                + "proponer un modelo o una orden, para ver si ya existe y cómo se llama exactamente.",
                entrada().texto("texto", "Parte de la referencia o del nombre.", true)
                        .texto("cliente", "La clave del cliente (AMI, APC…), si se sabe.", false).fin(), true));
        herramientas.add(herramienta("buscar_pieles", "Busca fichas de piel en la biblioteca de pieles de "
                + "Puntotres por el nombre de la piel o del proveedor. Úsala antes de proponer una ficha de piel.",
                entrada().texto("texto", "Parte del nombre de la piel o del proveedor.", true).fin(), true));
        for (TipoPropuesta tipo : tipos.todos()) {
            herramientas.add(herramienta(PROPONER + tipo.clave().toLowerCase(Locale.ROOT), "Propone dar de alta: "
                    + tipo.nombre() + ". " + tipo.descripcion() + "\n\nNO escribe nada en el sistema: deja una "
                    + "propuesta PENDIENTE y devuelve cómo ha quedado (con avisos si algo no casa). Enséñasela a "
                    + "la persona; solo si dice que sí, llama a aceptar_propuesta con su id.\n\nLOS FICHEROS NO VAN "
                    + "AQUÍ: si la persona te ha dado la ficha técnica (PDF) o fotos como ficheros de su PC, en cuanto "
                    + "tengas el id súbelos con el comando curl que devuelve esta herramienta en «documentos» (un -F "
                    + "por fichero, con su ruta). Sin eso la propuesta llega sin ficha ni fotos. Una imagen pegada en "
                    + "el chat no es un fichero: pide a la persona la ruta del fichero.\n\nCómo rellenar los "
                    + "campos (un dato que no tengas va vacío, nunca inventado):\n" + tipo.instrucciones(),
                    esquemaDe(tipo), false));
        }
        herramientas.add(herramienta("subir_documentos", "Da una dirección nueva para subir la ficha técnica "
                + "(PDF) y las fotos de una propuesta pendiente hecha desde esta conexión, con el comando curl listo "
                + "para ejecutar en el PC de la persona. Úsala si la que dio proponer_* ha caducado (dura "
                + SubidasClaude.HORAS + " horas) o el programa se ha reiniciado.",
                entrada().entero("id", "El id de la propuesta.").fin(), true));
        herramientas.add(herramienta("ver_propuesta", "Enseña una propuesta: su estado, sus datos y sus avisos.",
                entrada().entero("id", "El id de la propuesta.").fin(), true));
        herramientas.add(herramienta("aceptar_propuesta", "ACEPTA una propuesta: esto SÍ escribe en el sistema "
                + "(da de alta el modelo, crea la ficha, manda la orden al taller) a nombre del usuario de esta "
                + "conexión. Llámala únicamente después de enseñar la propuesta a la persona y de que haya "
                + "dicho que sí en esta conversación. Solo acepta propuestas hechas con proponer_* desde esta "
                + "conexión.",
                entrada().entero("id", "El id que devolvió proponer_*.").fin(), false));
        herramientas.add(herramienta("descartar_propuesta", "Descarta una propuesta pendiente hecha desde esta "
                + "conexión (por ejemplo, para volver a proponerla corregida). No borra nada.",
                entrada().entero("id", "El id de la propuesta.")
                        .texto("motivo", "Por qué se descarta.", false).fin(), false));
        return herramientas;
    }

    /**
     * Ejecuta una herramienta. No lanza por un dato que no vale: lo devuelve
     * como resultado con {@code isError}, que es como el protocolo quiere que
     * el modelo vea un fallo que puede corregir.
     */
    public ObjectNode llamar(String nombre, JsonNode argumentos, QuienAcepta quien) {
        JsonNode datos = argumentos == null || argumentos.isNull() ? mapper.createObjectNode() : argumentos;
        try {
            if (nombre != null && nombre.startsWith(PROPONER)) {
                return proponer(nombre.substring(PROPONER.length()), datos, quien);
            }
            return switch (nombre == null ? "" : nombre) {
                case "buscar_modelos" -> resultado(buscarModelos(datos));
                case "buscar_pieles" -> resultado(buscarPieles(datos));
                case "ver_propuesta" -> resultado(vista(id(datos)));
                case "subir_documentos" -> subirDocumentos(id(datos), quien);
                case "aceptar_propuesta" -> aceptar(id(datos), quien);
                case "descartar_propuesta" -> descartar(id(datos), datos.path("motivo").asText(""), quien);
                default -> error("No existe la herramienta " + nombre + ".");
            };
        } catch (IllegalArgumentException | IllegalStateException | java.util.NoSuchElementException e) {
            // También lo que ya no existe (el modelo de una orden que se borró entretanto): es algo que la sesión
            // puede contar y corregir, no un fallo del servidor.
            return error(e.getMessage() == null ? "No se ha podido." : e.getMessage());
        } catch (DataAccessException e) {
            return error("No se ha podido guardar (¿alguien lo ha dado de alta a la vez?).");
        }
    }

    // --- Las herramientas ---

    private JsonNode buscarModelos(JsonNode datos) {
        String texto = datos.path("texto").asText("").strip();
        if (texto.isEmpty()) {
            throw new IllegalArgumentException("Di qué buscar en «texto».");
        }
        String cliente = datos.path("cliente").asText("").strip().toUpperCase(Locale.ROOT);
        List<ModeloResumen> encontrados = modelos.listar(new Modelos.Filtro(cliente.isEmpty() ? null : cliente, null,
                null, texto, null));
        ObjectNode respuesta = mapper.createObjectNode();
        ArrayNode lista = respuesta.putArray("modelos");
        encontrados.stream().limit(MAXIMO_AL_BUSCAR).forEach(modelo -> lista.addObject()
                .put("id", modelo.id()).put("cliente", modelo.cliente()).put("referencia", modelo.codigo())
                .put("nombrePrototipo", modelo.nombrePrototipo()).put("nombre", modelo.nombre())
                .put("etapa", modelo.etapa() == null ? null : modelo.etapa().texto()));
        respuesta.put("total", encontrados.size());
        return respuesta;
    }

    private JsonNode buscarPieles(JsonNode datos) {
        String texto = datos.path("texto").asText("").strip();
        if (texto.isEmpty()) {
            throw new IllegalArgumentException("Di qué buscar en «texto».");
        }
        List<BibliotecaPieles.Fila> encontradas = pieles.buscar(new BibliotecaPieles.Filtro(texto, null, null, null,
                null, null, null, null));
        ObjectNode respuesta = mapper.createObjectNode();
        ArrayNode lista = respuesta.putArray("pieles");
        encontradas.stream().limit(MAXIMO_AL_BUSCAR).forEach(fila -> {
            ObjectNode piel = lista.addObject().put("id", fila.ficha().getId())
                    .put("proveedor", fila.proveedor() == null ? null : fila.proveedor().getNombre())
                    .put("nombre", fila.ficha().getNombre()).put("animal", fila.ficha().getAnimal())
                    .put("tipo", fila.ficha().getTipo()).put("grueso", fila.grueso());
            ArrayNode precios = piel.putArray("precios");
            fila.tramosTexto().forEach(precios::add);
        });
        respuesta.put("total", encontradas.size());
        return respuesta;
    }

    private ObjectNode proponer(String claveEnMinusculas, JsonNode elemento, QuienAcepta quien) {
        TipoPropuesta tipo = tipos.porClave(claveEnMinusculas.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("No existe la herramienta proponer_"
                        + claveEnMinusculas + "."));
        Long id = propuestas.proponer(tipo.clave(), elemento, quien, "Desde Claude · " + tipo.nombre());
        ObjectNode vista = vista(id);
        vista.set("documentos", subida(id, quien));
        vista.put("siguiente", "Está PENDIENTE: no se ha escrito nada. Si tienes la ficha técnica o fotos como "
                + "ficheros, súbelas ahora con el comando de «documentos». Después enséñasela a la persona, con sus "
                + "avisos. Si dice que sí, llama a aceptar_propuesta con id " + id + "; si hay que corregir algo, "
                + "descártala y vuelve a proponerla.");
        return resultado(vista);
    }

    private ObjectNode subirDocumentos(Long id, QuienAcepta quien) {
        suya(id, quien);
        if (!"PENDIENTE".equals(vista(id).path("estado").asText())) {
            throw new IllegalArgumentException("La propuesta " + id + " ya está resuelta: no se le pueden subir "
                    + "ficheros.");
        }
        return resultado(subida(id, quien));
    }

    /** La dirección de subida de esa propuesta, con el comando curl que la usa. */
    private ObjectNode subida(Long id, QuienAcepta quien) {
        String url = baseDelServidor() + SubidaMcp.RUTA + "/" + subidas.abrir(id, quien.usuarioId());
        ObjectNode documentos = mapper.createObjectNode();
        documentos.put("url", url);
        documentos.put("comando", "curl -sS -F \"fichero=@<ruta del fichero>\" " + url);
        documentos.put("comoUsarlo", "Ejecútalo en el PC de la persona con la ruta de cada fichero (un "
                + "-F \"fichero=@...\" por fichero; en Windows vale C:/Users/.../ficha.pdf). Sube la ficha técnica "
                + "y las fotos del modelo: hasta " + Propuestas.MAX_ADJUNTOS + " ficheros de "
                + Propuestas.MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB como mucho. La respuesta dice qué ha quedado "
                + "subido. Vale " + SubidasClaude.HORAS + " horas; después, pide otra con subir_documentos.");
        return documentos;
    }

    /** {@code http://servidor:8080}, tal como lo ha llamado la sesión; vacío fuera de una petición (los tests). */
    private static String baseDelServidor() {
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        } catch (IllegalStateException e) {
            return "";
        }
    }

    private ObjectNode aceptar(Long id, QuienAcepta quien) {
        suya(id, quien);
        String enlace = propuestas.aceptar(id, null, List.of(), ContextoAceptar.de(quien));
        ObjectNode respuesta = mapper.createObjectNode();
        respuesta.put("aceptada", true).put("id", id).put("enlace", enlace)
                .put("aNombreDe", quien.nombre());
        return resultado(respuesta);
    }

    private ObjectNode descartar(Long id, String motivo, QuienAcepta quien) {
        suya(id, quien);
        propuestas.descartar(id, motivo, quien);
        return resultado(mapper.createObjectNode().put("descartada", true).put("id", id));
    }

    /** Claude solo resuelve lo que ese usuario ha propuesto desde Claude: lo demás lo mira una persona en su pantalla. */
    private void suya(Long id, QuienAcepta quien) {
        if (!propuestas.esDeClaudeDe(id, quien)) {
            throw new IllegalArgumentException("Desde Claude solo se aceptan o se descartan las propuestas hechas "
                    + "con proponer_* desde esta conexión. Las demás se revisan en la pantalla de propuestas.");
        }
    }

    private ObjectNode vista(Long id) {
        Detalle detalle = propuestas.detalle(id)
                .orElseThrow(() -> new IllegalArgumentException("No hay ninguna propuesta " + id + "."));
        ObjectNode vista = mapper.createObjectNode();
        vista.put("id", detalle.propuesta().getId());
        vista.put("tipo", detalle.tipo() == null ? "Sin clasificar" : detalle.tipo().nombre());
        vista.put("estado", detalle.propuesta().getEstado().name());
        vista.put("titulo", detalle.propuesta().getTitulo());
        vista.set("datos", detalle.datos());
        ArrayNode avisos = vista.putArray("avisos");
        for (AvisoPropuesta aviso : detalle.avisos()) {
            avisos.addObject().put("campo", aviso.campo()).put("texto", aviso.texto())
                    .put("hayQueRevisarlo", aviso.revisar());
        }
        if (detalle.enlace() != null) {
            vista.put("enlace", detalle.enlace());
        }
        return vista;
    }

    // --- Piezas ---

    private static Long id(JsonNode datos) {
        JsonNode id = datos.path("id");
        if (!id.canConvertToLong() && !(id.isTextual() && id.asText().strip().matches("\\d+"))) {
            throw new IllegalArgumentException("Falta el «id» de la propuesta.");
        }
        return id.isTextual() ? Long.valueOf(id.asText().strip()) : id.asLong();
    }

    /** El esquema de entrada de proponer: un elemento del tipo, sin los números de documento (aquí no hay ficheros). */
    private ObjectNode esquemaDe(TipoPropuesta tipo) {
        try {
            ObjectNode elemento = (ObjectNode) mapper.readTree(tipo.esquema()).path("properties").path("elementos")
                    .path("items").deepCopy();
            ((ObjectNode) elemento.path("properties")).remove("documentos");
            ArrayNode requeridas = mapper.createArrayNode();
            elemento.path("required").forEach(campo -> {
                if (!"documentos".equals(campo.asText())) {
                    requeridas.add(campo.asText());
                }
            });
            elemento.set("required", requeridas);
            return elemento;
        } catch (JsonProcessingException | ClassCastException e) {
            throw new IllegalStateException("El esquema del tipo " + tipo.clave() + " no se deja leer", e);
        }
    }

    private ObjectNode herramienta(String nombre, String descripcion, ObjectNode esquema, boolean soloLee) {
        ObjectNode herramienta = mapper.createObjectNode();
        herramienta.put("name", nombre);
        herramienta.put("description", descripcion);
        herramienta.set("inputSchema", esquema);
        herramienta.putObject("annotations").put("readOnlyHint", soloLee);
        return herramienta;
    }

    private ObjectNode resultado(JsonNode contenido) {
        ObjectNode resultado = mapper.createObjectNode();
        resultado.putArray("content").addObject().put("type", "text").put("text", contenido.toPrettyString());
        resultado.put("isError", false);
        return resultado;
    }

    private ObjectNode error(String mensaje) {
        ObjectNode resultado = mapper.createObjectNode();
        resultado.putArray("content").addObject().put("type", "text").put("text", mensaje);
        resultado.put("isError", true);
        return resultado;
    }

    private Entrada entrada() {
        return new Entrada(mapper);
    }

    /** Monta el esquema de entrada de una herramienta sencilla. */
    private static final class Entrada {

        private final ObjectNode esquema;
        private final ObjectNode propiedades;
        private final ArrayNode requeridas;

        private Entrada(ObjectMapper mapper) {
            esquema = mapper.createObjectNode().put("type", "object");
            propiedades = esquema.putObject("properties");
            requeridas = esquema.putArray("required");
        }

        Entrada texto(String nombre, String descripcion, boolean obligatorio) {
            propiedades.putObject(nombre).put("type", "string").put("description", descripcion);
            if (obligatorio) {
                requeridas.add(nombre);
            }
            return this;
        }

        Entrada entero(String nombre, String descripcion) {
            propiedades.putObject(nombre).put("type", "integer").put("description", descripcion);
            requeridas.add(nombre);
            return this;
        }

        ObjectNode fin() {
            return esquema;
        }
    }
}
