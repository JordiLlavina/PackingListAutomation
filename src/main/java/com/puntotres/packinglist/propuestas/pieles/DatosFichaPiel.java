package com.puntotres.packinglist.propuestas.pieles;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Los datos de una propuesta de ficha de piel: lo que se guarda como JSON en
 * la propuesta, lo que pinta su formulario y lo que este devuelve al aceptar.
 *
 * Casi todo es <b>texto</b> a propósito: un valor que no pasa la validación
 * (un grueso mal escrito, un animal que no está en la lista) se queda en su
 * casilla tal cual, marcado, para que la persona lo arregle; con números se
 * perdería.
 *
 * Tres campos no los teclea nadie: los recalcula {@code TipoFichaPiel.refrescar}
 * mirando lo que hay hoy en la biblioteca, y lo que mande el formulario en
 * ellos no se cree.
 *
 * @param fichaId              la piel que ya existe (proveedor + nombre exactos): la propuesta es una actualización
 * @param proveedorId          el proveedor que ya existe con ese nombre exacto; null = proveedor nuevo
 * @param proveedoresParecidos los que se llaman parecido, para elegir uno: nunca se elige solo
 * @param grueso               como se teclea en la biblioteca: {@code 1,2} o {@code 1,1-1,3} (mm)
 * @param superficie           igual, en m²
 * @param stockService         {@code si}, {@code no} o vacío
 * @param tramos               precios en €/m² con su mínimo en m²
 * @param sustituirPrecios     en una actualización, cambiar los tramos guardados por estos
 * @param actual               en una actualización, lo que hay guardado: campo → valor
 * @param pisar                en una actualización, los campos con valor que la persona marca para cambiar
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DatosFichaPiel(Long fichaId, Long proveedorId, String proveedor, List<String> proveedoresParecidos,
                             String nombre, String refProveedor, String animal, String tipo, String grueso,
                             String superficie, String stockService, String moqPorColor, String plazoEntregaDias,
                             String fechaPrecios, String comentarios, List<Tramo> tramos, boolean sustituirPrecios,
                             String buscadaPara, Contacto contacto, Map<String, String> actual, List<String> pisar) {

    /** Un tramo de precio: el mínimo en m² y el precio en €/m², como texto. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tramo(String moq, String precio) {
    }

    /** Los datos de contacto del proveedor que aparecen en el documento. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Contacto(String nombre, String email, String telefono, String pais) {

        public static final Contacto VACIO = new Contacto("", "", "", "");
    }

    /** Los campos de la ficha que se guardan con {@code BibliotecaPieles.guardar}, en el orden del formulario. */
    public static final List<String> CAMPOS = List.of("refProveedor", "animal", "tipo", "grueso", "superficie",
            "stockService", "moqPorColor", "plazoEntregaDias", "fechaPrecios", "comentarios");

    public DatosFichaPiel {
        proveedor = texto(proveedor);
        proveedoresParecidos = proveedoresParecidos == null ? List.of() : List.copyOf(proveedoresParecidos);
        nombre = texto(nombre);
        refProveedor = texto(refProveedor);
        animal = texto(animal);
        tipo = texto(tipo);
        grueso = texto(grueso);
        superficie = texto(superficie);
        stockService = texto(stockService);
        moqPorColor = texto(moqPorColor);
        plazoEntregaDias = texto(plazoEntregaDias);
        fechaPrecios = texto(fechaPrecios);
        comentarios = texto(comentarios);
        tramos = tramos == null ? List.of() : List.copyOf(tramos);
        buscadaPara = texto(buscadaPara);
        contacto = contacto == null ? Contacto.VACIO : contacto;
        actual = actual == null ? Map.of() : Map.copyOf(actual);
        pisar = pisar == null ? List.of() : List.copyOf(pisar);
    }

    /** El formulario en blanco. */
    public static DatosFichaPiel vacios() {
        return new DatosFichaPiel(null, null, "", List.of(), "", "", "", "", "", "", "", "", "", "", "", List.of(),
                false, "", Contacto.VACIO, Map.of(), List.of());
    }

    /** El valor que trae la propuesta para ese campo de la ficha. */
    public String valor(String campo) {
        return switch (campo) {
            case "refProveedor" -> refProveedor;
            case "animal" -> animal;
            case "tipo" -> tipo;
            case "grueso" -> grueso;
            case "superficie" -> superficie;
            case "stockService" -> stockService;
            case "moqPorColor" -> moqPorColor;
            case "plazoEntregaDias" -> plazoEntregaDias;
            case "fechaPrecios" -> fechaPrecios;
            case "comentarios" -> comentarios;
            default -> "";
        };
    }

    /** Los mismos datos con lo que hay hoy en la biblioteca. */
    public DatosFichaPiel conLoQueHay(Long fichaId, Long proveedorId, List<String> parecidos,
                                      Map<String, String> actual) {
        return new DatosFichaPiel(fichaId, proveedorId, proveedor, parecidos, nombre, refProveedor, animal, tipo,
                grueso, superficie, stockService, moqPorColor, plazoEntregaDias, fechaPrecios, comentarios, tramos,
                sustituirPrecios, buscadaPara, contacto, actual, pisar);
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.strip();
    }
}
