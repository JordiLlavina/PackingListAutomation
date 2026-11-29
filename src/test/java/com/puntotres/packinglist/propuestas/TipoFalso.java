package com.puntotres.packinglist.propuestas;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.Directo;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Un tipo de propuesta de mentira para probar el núcleo sin pieles: casa
 * copiando lo extraído y «acepta» apuntando lo que le llega. Con el campo
 * {@code nombre} igual a {@code NO} su aceptar falla, para probar que entonces
 * no queda nada escrito.
 */
public class TipoFalso implements TipoPropuesta {

    public record Aceptada(ObjectNode datos, List<String> documentos, List<String> fotos) {
    }

    private final String clave;
    private final List<String> palabras;
    public final List<Aceptada> aceptadas = new CopyOnWriteArrayList<>();

    /** Quién aceptó cada vez (null desde la pantalla del menú) y con cuántos extras. */
    public final List<ContextoAceptar> contextos = new CopyOnWriteArrayList<>();

    /** Lo que se ha enviado directo: el texto literal de cada uno. */
    public final List<String> directos = new CopyOnWriteArrayList<>();

    /** Como un tipo de la app de modelos: no se acepta sin saber quién. */
    public volatile boolean exigeUsuario;

    /** Las frases que piden el envío directo. */
    public volatile List<String> frasesDirectas = List.of();

    public TipoFalso(String clave, String... palabras) {
        this.clave = clave;
        this.palabras = List.of(palabras);
    }

    @Override
    public String clave() {
        return clave;
    }

    @Override
    public String nombre() {
        return "Falso " + clave;
    }

    @Override
    public List<String> palabrasClave() {
        return palabras;
    }

    @Override
    public String descripcion() {
        return "Documentos de prueba del tipo " + clave + ".";
    }

    @Override
    public String instrucciones() {
        return "Extrae el nombre de cada cosa.";
    }

    @Override
    public String esquema() {
        return """
                {"type": "object", "additionalProperties": false, "required": ["elementos"],
                 "properties": {"elementos": {"type": "array", "items": {
                   "type": "object", "additionalProperties": false, "required": ["documentos", "nombre"],
                   "properties": {"documentos": {"type": "array", "items": {"type": "integer"}},
                                  "nombre": {"type": "string"}}}}}}
                """;
    }

    @Override
    public ObjectNode datosVacios() {
        return JsonNodeFactory.instance.objectNode().put("nombre", "");
    }

    @Override
    public Casado casar(JsonNode elemento, ContextoEntrada contexto) {
        String nombre = elemento.path("nombre").asText("");
        ObjectNode datos = JsonNodeFactory.instance.objectNode().put("nombre", nombre);
        if (contexto.instruccion() != null && !contexto.instruccion().isBlank()) {
            datos.put("instruccion", contexto.instruccion());
        }
        List<AvisoPropuesta> avisos = nombre.isBlank()
                ? List.of(new AvisoPropuesta("nombre", "Falta el nombre", true)) : List.of();
        return new Casado(nombre() + " " + nombre, datos, avisos);
    }

    @Override
    public ObjectNode refrescar(ObjectNode datos) {
        return datos;
    }

    @Override
    public String fragmento() {
        return "propuestas-ficha-piel :: formulario";
    }

    @Override
    public Map<String, Object> modeloDeRevision(ObjectNode datos) {
        return Map.of();
    }

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos) {
        if ("NO".equals(datos.path("nombre").asText())) {
            throw new IllegalArgumentException("Ese nombre no vale.");
        }
        aceptadas.add(new Aceptada(datos, documentos.stream().map(DocumentoEntrada::getNombre).toList(),
                fotos.stream().map(FotoElegida::nombre).toList()));
        return "falso:" + aceptadas.size();
    }

    @Override
    public String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos,
                          ContextoAceptar contexto) {
        String resultado = aceptar(datos, documentos, fotos);
        contextos.add(contexto);
        return resultado;
    }

    @Override
    public boolean exigeUsuario() {
        return exigeUsuario;
    }

    @Override
    public List<String> palabrasClaveDirectas() {
        return frasesDirectas;
    }

    /** Envía directo salvo que el texto diga DUDA: entonces no se atreve y lo explica. */
    @Override
    public Directo directo(ContextoEntrada contexto, List<DocumentoEntrada> documentos, QuienAcepta quien) {
        String texto = contexto.instruccion() == null ? "" : contexto.instruccion();
        if (texto.contains("REVIENTA")) {
            // Lo que no es una RuntimeException: quedarse sin memoria convirtiendo una imagen, por ejemplo.
            throw new OutOfMemoryError("de mentira");
        }
        if (texto.isBlank() || texto.contains("DUDA")) {
            return Directo.no("no está claro a qué se refiere");
        }
        directos.add(quien.nombre() + ": " + texto);
        return Directo.enviado("Directo " + texto, JsonNodeFactory.instance.objectNode().put("nombre", texto),
                "falso:directo-" + directos.size());
    }

    @Override
    public String enlace(String resultado) {
        return "/falso/" + resultado.substring(resultado.indexOf(':') + 1);
    }

    @Override
    public boolean admiteFotos() {
        return true;
    }
}
