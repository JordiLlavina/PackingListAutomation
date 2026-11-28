package com.puntotres.packinglist.propuestas.pieles;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.config.BibliotecaPielesProperties;
import com.puntotres.packinglist.persistence.FichaPiel;
import com.puntotres.packinglist.persistence.OrigenFicha;
import com.puntotres.packinglist.persistence.Proveedor;
import com.puntotres.packinglist.persistence.TipoEventoPiel;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.pieles.DatosFichaPiel.Contacto;
import com.puntotres.packinglist.propuestas.pieles.DatosFichaPiel.Tramo;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;
import com.puntotres.packinglist.service.pieles.BibliotecaPieles;
import com.puntotres.packinglist.service.pieles.Rango;

/**
 * La ficha técnica de una piel: el primer tipo de propuesta. De un PDF o una
 * foto de un proveedor sale la ficha de la biblioteca de pieles ya rellena.
 *
 * <b>El modelo LEE y copia; aquí se DECIDE</b>, y hay que conservar ese reparto
 * al tocar las instrucciones. El modelo tiene prohibido, y lo hace
 * {@link #casar}:
 * <ul>
 * <li><b>Convertir unidades.</b> Copia número y unidad; la cuenta (pie² y dm²
 * a m²) se hace en Java y va escrita en el aviso de su campo. Solo se
 * convierte superficie a superficie: otra moneda, un precio por kilo o por
 * piel o un mínimo en pieles dejan la casilla vacía, con un aviso y con lo
 * que ponía añadido a los comentarios.</li>
 * <li><b>Decidir qué proveedor es.</b> Solo el nombre exacto (normalizado como
 * la biblioteca) es ese proveedor; uno parecido se propone como nuevo con los
 * parecidos a la vista. Nunca se elige solo: no hay fusión de fichas.</li>
 * <li><b>Decidir si la piel ya existe.</b> Proveedor y nombre exactos = la
 * propuesta es una actualización.</li>
 * </ul>
 *
 * Al aceptar: una piel nueva nace con origen {@code AGENTE}; en una que ya
 * existe solo se rellenan los huecos (un campo con valor no se pisa salvo que
 * la persona lo marque) y los precios, que no tienen histórico, solo se
 * sustituyen si se marca.
 */
@Component
public class TipoFichaPiel implements TipoPropuesta {

    public static final String CLAVE = "FICHA_PIEL";

    private static final String PREFIJO_RESULTADO = "ficha_piel:";
    private static final int LARGO_COMENTARIOS = 4000;
    private static final String SI = "si";
    private static final String NO = "no";

    /** Lo que se quita de un nombre de proveedor para ver si se parece a otro (ya sin puntos: S.R.L. es SRL). */
    private static final java.util.Set<String> FORMAS_JURIDICAS = java.util.Set.of("SRL", "SPA", "SL", "SA", "SAS",
            "SLU", "SNC", "SAU", "SRLS", "GMBH", "LTD", "LLC", "INC", "CO", "BV", "SARL");

    private final BibliotecaPieles biblioteca;
    private final BibliotecaPielesProperties listas;
    private final ObjectMapper mapper;

    public TipoFichaPiel(BibliotecaPieles biblioteca, BibliotecaPielesProperties listas, ObjectMapper mapper) {
        this.biblioteca = biblioteca;
        this.listas = listas;
        this.mapper = mapper;
    }

    @Override
    public String clave() {
        return CLAVE;
    }

    @Override
    public String nombre() {
        return "Ficha de piel";
    }

    @Override
    public List<String> palabrasClave() {
        return List.of("piel", "ficha de piel", "ficha tecnica de piel");
    }

    @Override
    public String descripcion() {
        return "La ficha técnica, la oferta o la lista de precios de una piel o de varias (cuero, serraje, napa…) "
                + "que manda un proveedor o una curtiduría: nombre del artículo, grueso, superficie de la piel, "
                + "precios por superficie, mínimos de pedido, plazo de entrega.";
    }

    @Override
    public String instrucciones() {
        return """
                Vas a leer fichas técnicas, ofertas o listas de precios de PIELES (cuero) que un proveedor o \
                curtiduría manda a un fabricante de marroquinería. Devuelve un elemento por cada piel distinta.

                QUÉ ES UNA PIEL DISTINTA
                - Un artículo del proveedor con su nombre comercial (ALPACA TOUCH, NAPPA SOFT). Una lista de \
                precios con seis artículos son seis elementos.
                - Los COLORES de un mismo artículo NO son pieles distintas: es un solo elemento.
                - En "documentos" pon los números de los documentos de los que sale ese elemento.

                COPIA, NO INTERPRETES
                1. Copia cada dato tal como viene escrito. Si un dato no está, deja "" (o null en los números). \
                Nunca rellenes un hueco con lo que sería habitual.
                2. NO conviertas unidades ni monedas. Copia el número y, aparte, la unidad tal como la escribe el \
                documento ("sq.ft", "pie²", "m²", "dm²", "kg", "piel"). Si el documento da el precio en pies \
                cuadrados, el precio va en pies cuadrados.
                3. "proveedor" es la empresa que VENDE la piel (la curtiduría), con su nombre tal como aparece en \
                el documento o en su membrete. No es quien reenvía el correo ni el cliente para quien se busca. No \
                lo corrijas, no le quites ni le añadas "SRL", "SPA" o "S.L.".
                4. "nombre" es el nombre comercial del artículo, sin el color.
                5. "refProveedor": el código o referencia del artículo en el proveedor, si lo hay.

                MEDIDAS
                6. Grueso: "1,2-1,4 mm" es gruesoMinimo 1.2 y gruesoMaximo 1.4; un valor fijo va en los dos. \
                La unidad, en gruesoUnidad.
                7. Superficie: el tamaño medio de una piel ("18/22 sq.ft"), no el mínimo de pedido. Igual: mínimo, \
                máximo y unidad.

                PRECIOS
                8. Un tramo por cada precio. "precio" con su "precioUnidad" (por qué se cobra: m², sq.ft, kg, piel) \
                y su "moneda" tal como viene ("EUR", "€", "USD"). "minimo" es la cantidad mínima de ese precio con \
                su "minimoUnidad"; un precio sin mínimo lleva minimo null. En "textoOriginal", la línea del \
                documento tal cual.
                9. Un mínimo de pedido del que no se sabe el precio es un tramo con precio null.
                10. "minimoPorColor": "si" si el documento dice que el mínimo es por color; "no" si dice que es \
                del pedido entero; "" si no lo dice.
                11. "fechaOferta": la fecha del documento o de la oferta, como aaaa-mm-dd; "" si no la trae.

                SERVICIO
                12. "stockService": "si" si el documento dice que el artículo se sirve de stock (stock service, \
                pronta consegna, disponible en almacén); "no" si dice que se fabrica bajo pedido; "" si no lo dice.
                13. "plazoEntregaDias": el plazo de entrega en días, solo si el documento lo da en días o en \
                semanas exactas (4 semanas = 28); si no, null y el texto en "plazoTexto".

                LISTAS CERRADAS
                14. "animal" y "tipo" solo admiten los valores del esquema. Elige uno únicamente si el documento \
                lo dice (o lo dice su nombre: "serraje", "nubuck"); si no encaja ninguno, "". No fuerces el más \
                parecido.

                LO DEMÁS
                15. "comentarios": lo que el documento dice de la piel y no tiene casilla (acabado, curtición, \
                colores disponibles, condiciones de pago, portes), resumido en pocas frases y sin inventar.
                16. "buscadaPara": el cliente para el que se ha buscado la piel, SOLO si lo dice la indicación de \
                quien manda el documento ("para AMI"). Nunca lo deduzcas del documento.
                17. Contacto del proveedor (persona, email, teléfono, país): solo los que aparezcan en el documento.
                18. "avisos": una frase corta por cada duda de lectura (un número borroso, dos precios que no \
                cuadran, una tabla cortada). Si no hay dudas, lista vacía.

                ANIMALES ADMITIDOS: %s
                TIPOS ADMITIDOS: %s
                """.formatted(String.join(", ", listas.getAnimales()), String.join(", ", listas.getTipos()));
    }

    @Override
    public String esquema() {
        ObjectNode elemento = objeto();
        ObjectNode propiedades = elemento.putObject("properties");
        propiedades.set("documentos", lista(tipo("integer")));
        for (String campo : List.of("proveedor", "contactoProveedor", "emailProveedor", "telefonoProveedor",
                "paisProveedor", "nombre", "refProveedor")) {
            propiedades.set(campo, tipo("string"));
        }
        propiedades.set("animal", enumerado(listas.getAnimales()));
        propiedades.set("tipo", enumerado(listas.getTipos()));
        propiedades.set("gruesoMinimo", numero("number"));
        propiedades.set("gruesoMaximo", numero("number"));
        propiedades.set("gruesoUnidad", tipo("string"));
        propiedades.set("superficieMinima", numero("number"));
        propiedades.set("superficieMaxima", numero("number"));
        propiedades.set("superficieUnidad", tipo("string"));
        ObjectNode tramo = objeto();
        ObjectNode delTramo = tramo.putObject("properties");
        delTramo.set("precio", numero("number"));
        delTramo.set("precioUnidad", tipo("string"));
        delTramo.set("moneda", tipo("string"));
        delTramo.set("minimo", numero("number"));
        delTramo.set("minimoUnidad", tipo("string"));
        delTramo.set("textoOriginal", tipo("string"));
        requeridas(tramo);
        propiedades.set("tramos", lista(tramo));
        propiedades.set("minimoPorColor", enumerado(List.of(SI, NO)));
        propiedades.set("fechaOferta", tipo("string"));
        propiedades.set("stockService", enumerado(List.of(SI, NO)));
        propiedades.set("plazoEntregaDias", numero("integer"));
        propiedades.set("plazoTexto", tipo("string"));
        propiedades.set("comentarios", tipo("string"));
        propiedades.set("buscadaPara", tipo("string"));
        propiedades.set("avisos", lista(tipo("string")));
        requeridas(elemento);

        ObjectNode raiz = objeto();
        raiz.putObject("properties").set("elementos", lista(elemento));
        requeridas(raiz);
        return raiz.toPrettyString();
    }

    @Override
    public ObjectNode datosVacios() {
        return mapper.valueToTree(DatosFichaPiel.vacios());
    }

    // --- Casar ---

    @Override
    public Casado casar(JsonNode elemento, ContextoEntrada contexto) {
        List<AvisoPropuesta> avisos = new ArrayList<>();
        List<String> noConvertido = new ArrayList<>();

        String animal = listas.animal(elemento.path("animal").asText(""));
        if (!animal.isEmpty() && !listas.getAnimales().contains(animal)) {
            avisos.add(revisar("animal", "«" + animal + "» no está en la lista de animales: elige uno."));
        }
        String tipo = listas.tipo(elemento.path("tipo").asText(""));
        if (!tipo.isEmpty() && !listas.getTipos().contains(tipo)) {
            avisos.add(revisar("tipo", "«" + tipo + "» no está en la lista de tipos: elige uno."));
        }

        String grueso = grueso(elemento, avisos, noConvertido);
        String superficie = superficie(elemento, avisos, noConvertido);
        List<Tramo> tramos = tramos(elemento, avisos, noConvertido);

        Integer plazo = elemento.path("plazoEntregaDias").isInt() ? elemento.path("plazoEntregaDias").asInt() : null;
        String plazoTexto = elemento.path("plazoTexto").asText("").strip();
        if (plazo == null && !plazoTexto.isEmpty()) {
            noConvertido.add("Plazo de entrega: " + plazoTexto);
        }
        String fecha = elemento.path("fechaOferta").asText("").strip();
        if (!fecha.isEmpty() && !esFecha(fecha)) {
            avisos.add(revisar("fechaPrecios", "La fecha de la oferta venía como «" + fecha
                    + "»: escríbela como aaaa-mm-dd."));
            noConvertido.add("Fecha de la oferta: " + fecha);
            fecha = "";
        }

        String comentarios = elemento.path("comentarios").asText("").strip();
        if (!noConvertido.isEmpty()) {
            comentarios = (comentarios.isEmpty() ? "" : comentarios + "\n") + String.join("\n", noConvertido);
        }
        if (comentarios.length() > LARGO_COMENTARIOS) {
            comentarios = comentarios.substring(0, LARGO_COMENTARIOS);
        }

        for (JsonNode aviso : elemento.path("avisos")) {
            if (!aviso.asText("").isBlank()) {
                avisos.add(revisar("", aviso.asText().strip()));
            }
        }

        DatosFichaPiel datos = conLoQueHay(new DatosFichaPiel(null, null,
                BibliotecaPieles.normalizar(elemento.path("proveedor").asText("")), List.of(),
                BibliotecaPieles.normalizar(elemento.path("nombre").asText("")),
                BibliotecaPieles.normalizar(elemento.path("refProveedor").asText("")), animal, tipo, grueso,
                superficie, siNo(elemento.path("stockService").asText("")),
                siNo(elemento.path("minimoPorColor").asText("")), plazo == null ? "" : String.valueOf(plazo), fecha,
                comentarios, tramos, false, buscadaPara(elemento, contexto),
                new Contacto(elemento.path("contactoProveedor").asText(""),
                        elemento.path("emailProveedor").asText(""), elemento.path("telefonoProveedor").asText(""),
                        elemento.path("paisProveedor").asText("")), Map.of(), List.of()));

        if (datos.proveedor().isEmpty()) {
            avisos.add(revisar("proveedor", "El documento no dice el proveedor: escríbelo."));
        } else if (datos.proveedorId() == null && !datos.proveedoresParecidos().isEmpty()) {
            // Que sea nuevo sin parecidos no es un aviso: lo dice el título y lo dice su casilla.
            avisos.add(revisar("proveedor", "No hay ningún proveedor que se llame exactamente así. Se parece a: "
                    + String.join(", ", datos.proveedoresParecidos())
                    + ". Si es uno de ellos, elígelo; si no, se dará de alta como nuevo."));
        }
        if (datos.nombre().isEmpty()) {
            avisos.add(revisar("nombre", "El documento no dice el nombre de la piel: escríbelo."));
        }
        if (datos.fichaId() != null) {
            avisos.add(new AvisoPropuesta("", "Esta piel ya está en la biblioteca: es una actualización. Solo se "
                    + "rellenan los huecos; lo que ya tenía valor no cambia salvo que lo marques.", false));
        }
        return new Casado(titulo(datos), mapper.valueToTree(datos), avisos);
    }

    private String grueso(JsonNode elemento, List<AvisoPropuesta> avisos, List<String> noConvertido) {
        Double minimo = numero(elemento.path("gruesoMinimo"));
        Double maximo = numero(elemento.path("gruesoMaximo"));
        if (minimo == null && maximo == null) {
            return "";
        }
        String escrita = elemento.path("gruesoUnidad").asText("").strip();
        String unidad = ConversorUnidades.unidad(escrita);
        String rango = rango(minimo, maximo);
        if (unidad.isEmpty() || unidad.equals(ConversorUnidades.MM)) {
            return rango;
        }
        String original = "Grueso: " + rango + " " + escrita;
        avisos.add(revisar("grueso", "El documento da el grueso como «" + rango + " " + escrita
                + "»: no se convierte a mm. Escríbelo tú."));
        noConvertido.add(original);
        return "";
    }

    private String superficie(JsonNode elemento, List<AvisoPropuesta> avisos, List<String> noConvertido) {
        Double minimo = numero(elemento.path("superficieMinima"));
        Double maximo = numero(elemento.path("superficieMaxima"));
        if (minimo == null && maximo == null) {
            return "";
        }
        String escrita = elemento.path("superficieUnidad").asText("").strip();
        String unidad = ConversorUnidades.unidad(escrita);
        String rango = rango(minimo, maximo);
        if (unidad.equals(ConversorUnidades.M2)) {
            return rango;
        }
        Double minimoM2 = minimo == null ? null : ConversorUnidades.superficieAM2(minimo, unidad).orElse(null);
        Double maximoM2 = maximo == null ? null : ConversorUnidades.superficieAM2(maximo, unidad).orElse(null);
        if (minimoM2 == null && maximoM2 == null) {
            avisos.add(revisar("superficie", escrita.isEmpty()
                    ? "El documento da la superficie como «" + rango + "» sin decir la unidad: escríbela tú en m²."
                    : "El documento da la superficie como «" + rango + " " + escrita
                            + "»: no se convierte a m². Escríbela tú."));
            noConvertido.add("Superficie: " + rango + (escrita.isEmpty() ? "" : " " + escrita));
            return "";
        }
        String convertida = rango(minimoM2, maximoM2);
        avisos.add(new AvisoPropuesta("superficie", "Convertido: el documento dice " + rango + " " + escrita + "; "
                + cuenta(unidad, "÷") + " = " + convertida + " m².", false));
        return convertida;
    }

    private List<Tramo> tramos(JsonNode elemento, List<AvisoPropuesta> avisos, List<String> noConvertido) {
        List<Tramo> tramos = new ArrayList<>();
        for (JsonNode leido : elemento.path("tramos")) {
            Double precio = numero(leido.path("precio"));
            Double minimo = numero(leido.path("minimo"));
            if (precio == null && minimo == null) {
                continue;
            }
            String moneda = leido.path("moneda").asText("").strip();
            String escritaPrecio = leido.path("precioUnidad").asText("").strip();
            String escritaMinimo = leido.path("minimoUnidad").asText("").strip();
            String original = leido.path("textoOriginal").asText("").strip();
            String loQuePonia = original.isEmpty() ? descripcion(precio, moneda, escritaPrecio, minimo, escritaMinimo)
                    : original;
            List<String> motivos = new ArrayList<>();
            List<String> cuentas = new ArrayList<>();

            String precioM2 = "";
            if (precio != null) {
                String unidad = ConversorUnidades.unidad(escritaPrecio);
                Optional<Double> convertido = ConversorUnidades.precioPorM2(precio, unidad);
                if (!ConversorUnidades.esEuro(moneda)) {
                    motivos.add("el precio está en " + moneda + ", no en euros");
                } else if (convertido.isEmpty()) {
                    motivos.add(escritaPrecio.isEmpty() ? "el precio no dice por qué unidad se cobra"
                            : "el precio es por " + escritaPrecio + ", no por superficie");
                } else {
                    precioM2 = unidad.equals(ConversorUnidades.M2) ? comoViene(precio) : Rango.formato(convertido.get());
                    if (!unidad.equals(ConversorUnidades.M2)) {
                        cuentas.add(comoViene(precio) + " €/" + escritaPrecio + " " + cuenta(unidad, "×") + " = "
                                + precioM2 + " €/m²");
                    }
                }
            }
            String minimoM2 = "";
            if (minimo != null) {
                String unidad = ConversorUnidades.unidad(escritaMinimo);
                Optional<Double> convertido = ConversorUnidades.superficieAM2(minimo, unidad);
                if (convertido.isEmpty()) {
                    motivos.add(escritaMinimo.isEmpty() ? "el mínimo no dice en qué unidad va"
                            : "el mínimo va en " + escritaMinimo + ", no en superficie");
                } else {
                    minimoM2 = unidad.equals(ConversorUnidades.M2) ? comoViene(minimo) : Rango.formato(convertido.get());
                    if (!unidad.equals(ConversorUnidades.M2)) {
                        cuentas.add("mínimo " + comoViene(minimo) + " " + escritaMinimo + " "
                                + cuenta(unidad, "÷") + " = " + minimoM2 + " m²");
                    }
                }
            }
            if (!motivos.isEmpty()) {
                avisos.add(revisar("tramos", "«" + loQuePonia + "»: " + String.join(" y ", motivos)
                        + ". No se convierte: la casilla queda vacía y lo que ponía va a los comentarios."));
                noConvertido.add("Precio del documento: " + loQuePonia);
            }
            if (!cuentas.isEmpty()) {
                avisos.add(new AvisoPropuesta("tramos", "Convertido: " + String.join("; ", cuentas) + ".", false));
            }
            if (!precioM2.isEmpty() || !minimoM2.isEmpty()) {
                tramos.add(new Tramo(minimoM2, precioM2));
            }
        }
        return tramos;
    }

    // --- Lo que hay hoy ---

    @Override
    public ObjectNode refrescar(ObjectNode datos) {
        return mapper.valueToTree(conLoQueHay(leer(datos)));
    }

    /** Vuelve a mirar la biblioteca: qué proveedor es, cuáles se parecen y si la piel ya existe. */
    private DatosFichaPiel conLoQueHay(DatosFichaPiel datos) {
        String nombreProveedor = BibliotecaPieles.normalizar(datos.proveedor());
        Optional<Proveedor> proveedor = biblioteca.proveedorLlamado(nombreProveedor);
        List<String> parecidos = proveedor.isPresent() || nombreProveedor.isEmpty() ? List.of()
                : biblioteca.proveedores().stream().map(Proveedor::getNombre)
                        .filter(otro -> seParecen(nombreProveedor, otro)).toList();
        Optional<FichaPiel> ficha = proveedor.flatMap(suyo -> biblioteca.fichaDe(suyo.getId(), datos.nombre()));
        return datos.conLoQueHay(ficha.map(FichaPiel::getId).orElse(null),
                proveedor.map(Proveedor::getId).orElse(null), parecidos, ficha.map(this::loGuardado).orElse(Map.of()));
    }

    /**
     * Dos nombres de proveedor que podrían ser el mismo: quitando la forma
     * jurídica y la puntuación, son iguales o uno contiene al otro
     * ({@code CONCERIA TOSCANA SRL} y {@code CONCERIA TOSCANA}). Compartir la
     * primera palabra no basta: media Italia empieza por «CONCERIA», y una
     * lista de parecidos que sale siempre no avisa de nada.
     */
    static boolean seParecen(String uno, String otro) {
        String esenciaUno = esencia(uno);
        String esenciaOtro = esencia(otro);
        if (uno.equals(otro) || esenciaUno.length() < 4 || esenciaOtro.length() < 4) {
            return false;
        }
        return esenciaUno.contains(esenciaOtro) || esenciaOtro.contains(esenciaUno);
    }

    /** El nombre sin puntuación ni forma jurídica. */
    private static String esencia(String nombre) {
        List<String> palabras = new ArrayList<>();
        for (String palabra : nombre.replaceAll("[^\\p{L}\\p{N} ]+", "").trim().split("\\s+")) {
            if (!FORMAS_JURIDICAS.contains(palabra)) {
                palabras.add(palabra);
            }
        }
        return String.join(" ", palabras);
    }

    private Map<String, String> loGuardado(FichaPiel ficha) {
        Map<String, String> actual = new LinkedHashMap<>();
        actual.put("refProveedor", ficha.getRefProveedor());
        actual.put("animal", ficha.getAnimal());
        actual.put("tipo", ficha.getTipo());
        actual.put("grueso", new Rango(ficha.getGruesoMinMm(), ficha.getGruesoMaxMm()).texto());
        actual.put("superficie", new Rango(ficha.getSuperficieMinM2(), ficha.getSuperficieMaxM2()).texto());
        actual.put("stockService", siNo(ficha.getStockService()));
        actual.put("moqPorColor", siNo(ficha.getMoqPorColor()));
        actual.put("plazoEntregaDias", ficha.getPlazoEntregaDias() == null ? ""
                : String.valueOf(ficha.getPlazoEntregaDias()));
        actual.put("fechaPrecios", ficha.getFechaPrecios() == null ? "" : ficha.getFechaPrecios().toString());
        actual.put("comentarios", ficha.getComentarios());
        return actual;
    }

    @Override
    public String fragmento() {
        return "propuestas-ficha-piel :: formulario";
    }

    @Override
    public Map<String, Object> modeloDeRevision(ObjectNode datos) {
        DatosFichaPiel leidos = leer(datos);
        Map<String, Object> modelo = new LinkedHashMap<>();
        modelo.put("piel", leidos);
        modelo.put("animales", listas.getAnimales());
        modelo.put("tiposPiel", listas.getTipos());
        modelo.put("proveedores", biblioteca.proveedores().stream().map(Proveedor::getNombre).toList());
        modelo.put("preciosGuardados", leidos.fichaId() == null ? List.of()
                : biblioteca.preciosDe(leidos.fichaId()).stream()
                        .map(tramo -> (tramo.getMoqM2() == null ? "sin mínimo" : "desde "
                                + Rango.formato(tramo.getMoqM2()) + " m²") + ": "
                                + (tramo.getPrecioEurM2() == null ? "precio por saber"
                                        : Rango.formato(tramo.getPrecioEurM2()) + " €/m²"))
                        .toList());
        return modelo;
    }

    // --- Aceptar ---

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos) {
        DatosFichaPiel leidos = leer(datos);
        if (leidos.proveedor().isEmpty() || leidos.nombre().isEmpty()) {
            throw new IllegalArgumentException("La piel necesita proveedor y nombre.");
        }
        Proveedor proveedor = biblioteca.asegurarProveedor(leidos.proveedor());
        Optional<FichaPiel> existente = biblioteca.fichaDe(proveedor.getId(), leidos.nombre());
        boolean actualizacion = leidos.fichaId() != null;
        if (!actualizacion && existente.isPresent()) {
            throw new IllegalStateException("Esa piel ya está en la biblioteca: vuelve a abrir la propuesta para "
                    + "verla como actualización.");
        }
        if (actualizacion && (existente.isEmpty() || !existente.get().getId().equals(leidos.fichaId()))) {
            throw new IllegalStateException("La piel que se iba a actualizar ya no es la misma (se ha borrado o ha "
                    + "cambiado de nombre): vuelve a abrir la propuesta.");
        }
        FichaPiel ficha = actualizacion ? existente.get()
                : biblioteca.crear(proveedor.getNombre(), leidos.nombre(), null, null, OrigenFicha.AGENTE).ficha();
        Long id = ficha.getId();

        Map<String, String> actual = actualizacion ? loGuardado(ficha) : Map.of();
        Map<String, String> campos = new LinkedHashMap<>();
        for (String campo : DatosFichaPiel.CAMPOS) {
            String nuevo = leidos.valor(campo);
            boolean hueco = actual.getOrDefault(campo, "").isBlank();
            if (!actualizacion || (hueco && !nuevo.isBlank()) || (!hueco && leidos.pisar().contains(campo))) {
                campos.put(campo, nuevo);
            }
        }
        biblioteca.guardar(id, campos);

        // En una piel que ya existe los precios solo se sustituyen marcándolo... salvo que no tenga ninguno:
        // entonces los del documento rellenan un hueco, como cualquier otro campo vacío.
        boolean sinPrecios = actualizacion && biblioteca.preciosDe(id).isEmpty();
        if (!actualizacion || leidos.sustituirPrecios() || sinPrecios) {
            List<BibliotecaPieles.Tramo> tramos = leidos.tramos().stream()
                    .map(tramo -> new BibliotecaPieles.Tramo(
                            BibliotecaPieles.numero(tramo.moq(), "El mínimo de un precio"),
                            BibliotecaPieles.numero(tramo.precio(), "El precio")))
                    .toList();
            if (!actualizacion || !tramos.isEmpty()) {
                biblioteca.guardarPrecios(id, tramos);
            }
        }
        for (DocumentoEntrada documento : documentos) {
            biblioteca.guardarDocumento(id, documento.getNombre(), documento.getMime(), documento.getContenido());
        }
        for (FotoElegida foto : fotos) {
            biblioteca.guardarFoto(id, foto.nombre(), foto.jpeg());
        }
        if (!leidos.buscadaPara().isEmpty()) {
            biblioteca.apuntar(id, LocalDate.now(), leidos.buscadaPara(), TipoEventoPiel.BUSCADA, null, null);
        }
        contacto(proveedor, leidos.contacto());
        return PREFIJO_RESULTADO + id;
    }

    /** Los datos de contacto son del proveedor, que comparten todas sus pieles: solo rellenan huecos. */
    private void contacto(Proveedor proveedor, Contacto contacto) {
        rellenar(proveedor, "contacto", proveedor.getContacto(), contacto.nombre());
        rellenar(proveedor, "email", proveedor.getEmail(), contacto.email());
        rellenar(proveedor, "telefono", proveedor.getTelefono(), contacto.telefono());
        rellenar(proveedor, "pais", proveedor.getPais(), contacto.pais());
    }

    private void rellenar(Proveedor proveedor, String campo, String guardado, String nuevo) {
        if (guardado.isBlank() && nuevo != null && !nuevo.isBlank()) {
            biblioteca.guardarCampoProveedor(proveedor.getId(), campo, nuevo.strip());
        }
    }

    @Override
    public String enlace(String resultado) {
        return resultado != null && resultado.startsWith(PREFIJO_RESULTADO)
                ? "/biblioteca-pieles/" + resultado.substring(PREFIJO_RESULTADO.length()) : "/biblioteca-pieles";
    }

    @Override
    public boolean admiteFotos() {
        return true;
    }

    // --- Ayudas ---

    private DatosFichaPiel leer(ObjectNode datos) {
        try {
            return mapper.treeToValue(datos, DatosFichaPiel.class);
        } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Los datos de la propuesta no se entienden: vuelve a abrirla.");
        }
    }

    private static String titulo(DatosFichaPiel datos) {
        String nombre = datos.nombre().isEmpty() ? "sin nombre" : datos.nombre();
        String proveedor = datos.proveedor().isEmpty() ? "proveedor por saber"
                : (datos.proveedorId() == null ? "proveedor nuevo: " : "") + datos.proveedor();
        return "Piel " + nombre + " · " + proveedor + (datos.fichaId() != null ? " · ya está en la biblioteca" : "");
    }

    /** Un valor o un rango como se teclea en la biblioteca; con un solo extremo, ese valor fijo. */
    private static String rango(Double minimo, Double maximo) {
        Double uno = minimo != null ? minimo : maximo;
        Double otro = maximo != null ? maximo : minimo;
        return new Rango(Math.min(uno, otro), Math.max(uno, otro)).texto();
    }

    /** La cuenta que se enseña, con el factor entero y no redondeado: «÷ 10,7639» o «× 100». */
    private static String cuenta(String unidad, String operacion) {
        return operacion + " " + (unidad.equals(ConversorUnidades.FT2)
                ? String.valueOf(ConversorUnidades.PIES2_POR_M2).replace('.', ',') : "100");
    }

    /**
     * Para quién se ha buscado la piel. Solo cuenta si quien la manda ha escrito una indicación: el modelo lo saca
     * de ahí («para AMI»), y sin indicación lo que venga en ese campo ha salido del documento, que no decide a qué
     * cliente se apunta una búsqueda.
     */
    private static String buscadaPara(JsonNode elemento, ContextoEntrada contexto) {
        boolean conIndicacion = contexto != null && contexto.instruccion() != null
                && !contexto.instruccion().isBlank();
        return conIndicacion ? BibliotecaPieles.normalizar(elemento.path("buscadaPara").asText("")) : "";
    }

    /** Un número del documento tal como viene, sin redondearlo a dos decimales: 3,875 no es 3,88. */
    private static String comoViene(double valor) {
        return new java.text.DecimalFormat("0.####", java.text.DecimalFormatSymbols.getInstance(
                java.util.Locale.forLanguageTag("es"))).format(valor);
    }

    private static String descripcion(Double precio, String moneda, String unidadPrecio, Double minimo,
                                      String unidadMinimo) {
        String texto = precio == null ? "" : comoViene(precio) + " " + (moneda.isEmpty() ? "" : moneda)
                + (unidadPrecio.isEmpty() ? "" : "/" + unidadPrecio);
        if (minimo != null) {
            texto += (texto.isEmpty() ? "" : ", ") + "mínimo " + comoViene(minimo) + " " + unidadMinimo;
        }
        return texto.strip();
    }

    private static Double numero(JsonNode nodo) {
        return nodo != null && nodo.isNumber() && nodo.asDouble() >= 0 ? nodo.asDouble() : null;
    }

    private static boolean esFecha(String texto) {
        try {
            LocalDate.parse(texto);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static String siNo(String texto) {
        String limpio = texto == null ? "" : texto.strip().toLowerCase();
        return switch (limpio) {
            case "si", "sí", "true" -> SI;
            case "no", "false" -> NO;
            default -> "";
        };
    }

    private static String siNo(Boolean valor) {
        return valor == null ? "" : (valor ? SI : NO);
    }

    private static AvisoPropuesta revisar(String campo, String texto) {
        return new AvisoPropuesta(campo, texto, true);
    }

    private static ObjectNode objeto() {
        ObjectNode objeto = JsonNodeFactory.instance.objectNode();
        objeto.put("type", "object");
        objeto.put("additionalProperties", false);
        return objeto;
    }

    /** Todas las propiedades son obligatorias: es lo que pide la salida estructurada. */
    private static void requeridas(ObjectNode objeto) {
        ArrayNode requeridas = objeto.putArray("required");
        objeto.path("properties").fieldNames().forEachRemaining(requeridas::add);
    }

    private static ObjectNode tipo(String tipo) {
        return JsonNodeFactory.instance.objectNode().put("type", tipo);
    }

    /** Un número que puede faltar: la única unión de tipos que se permite (la API admite 16 por esquema). */
    private static ObjectNode numero(String tipo) {
        ObjectNode nodo = JsonNodeFactory.instance.objectNode();
        nodo.putArray("type").add(tipo).add("null");
        return nodo;
    }

    private static ObjectNode lista(ObjectNode elementos) {
        ObjectNode nodo = tipo("array");
        nodo.set("items", elementos);
        return nodo;
    }

    /** Uno de esos valores, o vacío si el documento no lo dice. */
    private static ObjectNode enumerado(List<String> valores) {
        ObjectNode nodo = tipo("string");
        ArrayNode admitidos = nodo.putArray("enum");
        valores.forEach(admitidos::add);
        admitidos.add("");
        return nodo;
    }
}
