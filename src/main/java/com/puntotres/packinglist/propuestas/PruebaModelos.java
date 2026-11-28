package com.puntotres.packinglist.propuestas;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.Clasificacion;
import com.puntotres.packinglist.propuestas.ia.Extraccion;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.ia.Material;
import com.puntotres.packinglist.propuestas.ia.Uso;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntradaRepository;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.PasoIa;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * La prueba de modelos: la misma entrada, leída por varios modelos, lado a
 * lado, para que quien paga la factura mida y elija él. Sin esto, comparar
 * dos modelos sería cambiar el ajuste y esperar a que lleguen correos.
 *
 * <b>No crea ni cambia ninguna propuesta y no escribe en ningún sitio del
 * programa</b>: solo deja una fila por modelo en {@code llamada_ia}, marcada
 * como prueba, con lo que devolvió (o su error), para volver a verla. Esas
 * filas no cuentan en el coste medido de las lecturas.
 *
 * <b>Gasta API</b>: cada modelo marcado es una llamada de pago, y la pantalla
 * lo dice antes de lanzarla.
 *
 * Compara lo que el modelo <b>devuelve</b>, antes de que Java lo case con lo
 * que ya existe: es donde un modelo se distingue de otro. Corre en el hilo de
 * las propuestas, así que no hay dos llamadas a la IA a la vez.
 */
@Service
public class PruebaModelos {

    /** Las entradas que se ofrecen para probar. */
    static final int ENTRADAS_RECIENTES = 20;

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final Locale ES = Locale.forLanguageTag("es");

    /** Una entrada que se puede elegir para la prueba. */
    public record EntradaDePrueba(Long id, String rotulo) {
    }

    /** Lo que hizo un modelo: lo que tardó, gastó y costó, o su error; {@code pendiente} si aún no ha terminado. */
    public record Columna(String modeloId, String nombre, boolean pendiente, String medida, String error) {
    }

    /** Un dato de la respuesta, con lo que puso cada modelo; {@code distinto} si no coinciden. */
    public record FilaCampo(String campo, List<String> valores, boolean distinto) {
    }

    /** La comparación, tal como va: se puede pedir mientras corre. */
    public record ResultadoPrueba(boolean terminada, List<Columna> columnas, List<FilaCampo> filas) {
    }

    /** Lo pedido en una prueba en marcha: sin esto no se sabría qué modelos faltan por contestar. */
    private record Pedido(List<String> modelos) {
    }

    private final LectorIa lector;
    private final AjustesIa ajustes;
    private final TiposPropuesta tipos;
    private final PropuestasProperties props;
    private final ProcesadorEntradas procesador;
    private final EntradaPropuestaRepository entradas;
    private final DocumentoEntradaRepository documentos;
    private final LlamadaIaRepository llamadas;
    private final ObjectMapper mapper;
    private final Map<String, Pedido> enMarcha = new ConcurrentHashMap<>();

    public PruebaModelos(LectorIa lector, AjustesIa ajustes, TiposPropuesta tipos, PropuestasProperties props,
                         ProcesadorEntradas procesador, EntradaPropuestaRepository entradas,
                         DocumentoEntradaRepository documentos, LlamadaIaRepository llamadas, ObjectMapper mapper) {
        this.lector = lector;
        this.ajustes = ajustes;
        this.tipos = tipos;
        this.props = props;
        this.procesador = procesador;
        this.entradas = entradas;
        this.documentos = documentos;
        this.llamadas = llamadas;
        this.mapper = mapper;
    }

    /** Las últimas entradas con algún documento, la más reciente primero. */
    public List<EntradaDePrueba> entradasRecientes() {
        List<EntradaDePrueba> recientes = new ArrayList<>();
        for (EntradaPropuesta entrada : entradas.ultimasConDocumentos(PageRequest.of(0, ENTRADAS_RECIENTES))) {
            String que = entrada.getAsunto() != null && !entrada.getAsunto().isBlank() ? "«" + entrada.getAsunto() + "»"
                    : documentos.resumenes(List.of(entrada.getId())).stream().findFirst()
                            .map(documento -> documento.nombre()).orElse("sin nombre");
            recientes.add(new EntradaDePrueba(entrada.getId(), que + " · " + FECHA.format(entrada.getRecibida())));
        }
        return recientes;
    }

    /** Lo que costaría la prueba con el email de referencia; null si falta la referencia o el precio de algún modelo. */
    public Double estimado(String clave, List<String> modelos) {
        PasoIa paso = AjustesIa.CLASIFICAR.equals(clave) ? PasoIa.CLASIFICAR : PasoIa.EXTRAER;
        double total = 0;
        for (String modelo : modelos == null ? List.<String>of() : modelos) {
            Double suyo = ajustes.estimado(modelo, paso);
            if (suyo == null) {
                return null;
            }
            total += suyo;
        }
        return total;
    }

    /**
     * Lanza la prueba y vuelve enseguida con su identificador; el resultado se
     * pide con {@link #resultado}.
     *
     * @param clave {@code CLASIFICAR} o la clave de un tipo
     * @throws IllegalArgumentException si no hay IA, la lectura o la entrada no
     *                                  existen, no se marca ningún modelo o
     *                                  alguno no está en la lista
     */
    public String lanzar(String clave, Long entradaId, List<String> modelos) {
        if (!lector.disponible()) {
            throw new IllegalArgumentException("La lectura con IA no está configurada: no hay con qué probar.");
        }
        TipoPropuesta tipo = AjustesIa.CLASIFICAR.equals(clave) ? null : tipos.porClave(clave)
                .orElseThrow(() -> new IllegalArgumentException("No hay ninguna lectura que se llame " + clave + "."));
        if (entradaId == null || !entradas.existsById(entradaId)) {
            throw new IllegalArgumentException("Esa entrada ya no existe.");
        }
        List<String> pedidos = new ArrayList<>(new LinkedHashSet<>(modelos == null ? List.<String>of() : modelos));
        if (pedidos.isEmpty()) {
            throw new IllegalArgumentException("Marca al menos un modelo.");
        }
        for (String modelo : pedidos) {
            if (props.modelo(modelo).isEmpty()) {
                throw new IllegalArgumentException("El modelo " + modelo + " no está en la lista de los que se "
                        + "pueden elegir.");
            }
        }
        String pruebaId = UUID.randomUUID().toString();
        enMarcha.put(pruebaId, new Pedido(pedidos));
        procesador.enElHilo(() -> correr(pruebaId, tipo, entradaId, pedidos));
        return pruebaId;
    }

    private void correr(String pruebaId, TipoPropuesta tipo, Long entradaId, List<String> modelos) {
        try {
            EntradaPropuesta entrada = entradas.findById(entradaId).orElseThrow();
            List<DocumentoEntrada> susDocumentos = documentos.findByEntradaIdOrderById(entradaId);
            Material material = new Material(entrada.getTexto(), entrada.getInstruccion(),
                    procesador.preparar(susDocumentos, new ArrayList<>()));
            PasoIa paso = tipo == null ? PasoIa.CLASIFICAR : PasoIa.EXTRAER;
            String claveTipo = tipo == null ? null : tipo.clave();
            for (String modelo : modelos) {
                try {
                    JsonNode json;
                    Uso uso;
                    if (tipo == null) {
                        Clasificacion clasificacion = lector.clasificar(modelo, material, tipos.todos());
                        json = mapper.valueToTree(Map.of("repartos", clasificacion.repartos()));
                        uso = clasificacion.uso();
                    } else {
                        Extraccion extraccion = lector.extraer(modelo, material, tipo);
                        json = extraccion.json();
                        uso = extraccion.uso();
                    }
                    llamadas.save(new LlamadaIa(entradaId, paso, claveTipo, modelo, uso.entrada(), uso.salida(),
                            uso.cacheLeidos(), uso.cacheEscritos(), uso.segundos())
                            .dePrueba(pruebaId, mapper.writeValueAsString(json), null));
                } catch (RuntimeException | JsonProcessingException fallo) {
                    // El fallo de un modelo es un resultado de la prueba, no el fin de la prueba.
                    String motivo = fallo.getMessage() == null || fallo.getMessage().isBlank()
                            ? fallo.getClass().getSimpleName() : fallo.getMessage();
                    llamadas.save(new LlamadaIa(entradaId, paso, claveTipo, modelo, 0, 0, 0, 0, 0)
                            .dePrueba(pruebaId, null, motivo));
                }
            }
        } finally {
            enMarcha.remove(pruebaId);
        }
    }

    /** La comparación de una prueba, en marcha o ya terminada; vacío si ese identificador no es de ninguna. */
    public Optional<ResultadoPrueba> resultado(String pruebaId) {
        Pedido pedido = pruebaId == null ? null : enMarcha.get(pruebaId);
        List<LlamadaIa> hechas = pruebaId == null ? List.of() : llamadas.findByPruebaIdOrderById(pruebaId);
        if (pedido == null && hechas.isEmpty()) {
            return Optional.empty();
        }
        Map<String, LlamadaIa> porModelo = new LinkedHashMap<>();
        hechas.forEach(llamada -> porModelo.put(llamada.getModelo(), llamada));
        List<String> modelos = pedido != null ? pedido.modelos() : new ArrayList<>(porModelo.keySet());

        List<Columna> columnas = new ArrayList<>();
        List<Map<String, String>> datos = new ArrayList<>();
        Set<String> campos = new LinkedHashSet<>();
        for (String modelo : modelos) {
            LlamadaIa llamada = porModelo.get(modelo);
            Map<String, String> suyos = new LinkedHashMap<>();
            if (llamada != null && llamada.getResultado() != null) {
                aplanar("", leer(llamada.getResultado()), suyos);
            }
            campos.addAll(suyos.keySet());
            datos.add(suyos);
            columnas.add(new Columna(modelo, ajustes.nombreDe(modelo), llamada == null,
                    llamada == null || llamada.getError() != null ? "" : medida(llamada),
                    llamada == null ? null : llamada.getError()));
        }
        List<FilaCampo> filas = new ArrayList<>();
        for (String campo : campos) {
            List<String> valores = datos.stream().map(suyos -> suyos.getOrDefault(campo, "")).toList();
            if (valores.stream().allMatch(String::isBlank)) {
                continue;
            }
            // Solo se comparan los modelos que han contestado: uno que falló no hace «distinto» un campo.
            Set<String> distintos = new LinkedHashSet<>();
            for (int i = 0; i < columnas.size(); i++) {
                if (!columnas.get(i).pendiente() && columnas.get(i).error() == null) {
                    distintos.add(valores.get(i).strip());
                }
            }
            filas.add(new FilaCampo(campo, valores, distintos.size() > 1));
        }
        return Optional.of(new ResultadoPrueba(pedido == null, columnas, filas));
    }

    private String medida(LlamadaIa llamada) {
        Double importe = ajustes.importe(llamada);
        return String.format(ES, "%.0f s · %,d + %,d tokens", llamada.getSegundos(), llamada.getTokensEntrada(),
                llamada.getTokensSalida())
                + (importe == null ? "" : " · " + String.format(ES, importe >= 0.1 ? "%.2f $"
                        : importe >= 0.01 ? "%.3f $" : "%.4f $", importe));
    }

    private JsonNode leer(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            return mapper.createObjectNode();
        }
    }

    /**
     * La respuesta como una lista de «campo → valor» que se pueda comparar
     * fila a fila: cada elemento con su número delante, las listas de datos
     * sueltos en una línea y las de objetos numeradas.
     */
    private static void aplanar(String ruta, JsonNode nodo, Map<String, String> salida) {
        if (nodo == null || nodo.isNull() || nodo.isMissingNode()) {
            return;
        }
        if (nodo.isObject()) {
            nodo.properties().forEach(campo -> aplanar(ruta.isEmpty() ? campo.getKey() : ruta + " · " + campo.getKey(),
                    campo.getValue(), salida));
        } else if (nodo.isArray()) {
            boolean deObjetos = nodo.size() > 0 && nodo.get(0).isContainerNode();
            if (!deObjetos) {
                List<String> valores = new ArrayList<>();
                nodo.forEach(valor -> valores.add(valor.asText()));
                salida.put(ruta, String.join(", ", valores));
                return;
            }
            String nombre = switch (ruta) {
                case "elementos" -> "Elemento";
                case "repartos" -> "Reparto";
                default -> ruta;
            };
            for (int i = 0; i < nodo.size(); i++) {
                aplanar(nombre + " " + (i + 1), nodo.get(i), salida);
            }
        } else {
            salida.put(ruta, nodo.asText());
        }
    }
}
