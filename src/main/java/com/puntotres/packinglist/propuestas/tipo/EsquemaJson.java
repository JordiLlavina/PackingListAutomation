package com.puntotres.packinglist.propuestas.tipo;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Las piezas con las que un tipo monta el JSON Schema de su respuesta
 * ({@link TipoPropuesta#esquema}), con las reglas de la salida estructurada de
 * la API: todo objeto cierra sus propiedades y las declara todas obligatorias,
 * y solo los números admiten {@code null} (la API limita a 16 las uniones de
 * tipo por esquema), así que un texto que falta es {@code ""}.
 */
public final class EsquemaJson {

    private EsquemaJson() {
    }

    public static ObjectNode objeto() {
        ObjectNode objeto = JsonNodeFactory.instance.objectNode();
        objeto.put("type", "object");
        objeto.put("additionalProperties", false);
        return objeto;
    }

    /** Todas las propiedades son obligatorias: es lo que pide la salida estructurada. */
    public static void requeridas(ObjectNode objeto) {
        ArrayNode requeridas = objeto.putArray("required");
        objeto.path("properties").fieldNames().forEachRemaining(requeridas::add);
    }

    public static ObjectNode tipo(String tipo) {
        return JsonNodeFactory.instance.objectNode().put("type", tipo);
    }

    public static ObjectNode lista(ObjectNode elementos) {
        ObjectNode nodo = tipo("array");
        nodo.set("items", elementos);
        return nodo;
    }

    /** Uno de esos valores, o vacío si el documento no lo dice. */
    public static ObjectNode enumerado(List<String> valores) {
        ObjectNode nodo = tipo("string");
        ArrayNode admitidos = nodo.putArray("enum");
        valores.forEach(admitidos::add);
        admitidos.add("");
        return nodo;
    }

    /** El esquema entero de un tipo: un objeto con {@code elementos}, una lista de ese elemento. */
    public static String deElementos(ObjectNode elemento) {
        requeridas(elemento);
        ObjectNode raiz = objeto();
        raiz.putObject("properties").set("elementos", lista(elemento));
        requeridas(raiz);
        return raiz.toPrettyString();
    }
}
