package com.puntotres.packinglist.propuestas;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.propuestas.ia.Clasificacion;
import com.puntotres.packinglist.propuestas.ia.DocumentoParaIa;
import com.puntotres.packinglist.propuestas.ia.Extraccion;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.ia.Material;
import com.puntotres.packinglist.propuestas.ia.Reparto;
import com.puntotres.packinglist.propuestas.ia.Uso;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * La IA de los tests: lo que «lee» lo pone cada test, y apunta cada llamada
 * que recibe (paso, tipo, modelo y documentos) para comprobar qué se le mandó.
 * Ningún test llama a la API de verdad.
 */
public class LectorIaFalso implements LectorIa {

    /** Lo que gasta cada clasificación de mentira. */
    public static final Uso USO_CLASIFICAR = new Uso(1_000, 50, 0, 0, 1.5);

    /** Lo que gasta cada extracción de mentira. */
    public static final Uso USO_EXTRAER = new Uso(2_000, 300, 0, 0, 2.5);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public volatile boolean disponible;
    public volatile Function<Material, List<Reparto>> clasificador;
    public volatile BiFunction<Material, TipoPropuesta, String> extractor;
    public volatile RuntimeException fallo;

    /** Si no es null, lo que extrae cada MODELO (para la prueba de modelos); puede lanzar. */
    public volatile Function<String, String> extractorPorModelo;
    public final List<String> llamadas = new CopyOnWriteArrayList<>();
    public final List<Material> materiales = new CopyOnWriteArrayList<>();

    public LectorIaFalso() {
        reiniciar();
    }

    /** Como recién creado: disponible, sin clasificar nada, sin extraer nada y sin fallar. */
    public void reiniciar() {
        disponible = true;
        clasificador = material -> List.of();
        extractor = (material, tipo) -> "{\"elementos\": []}";
        fallo = null;
        extractorPorModelo = null;
        llamadas.clear();
        materiales.clear();
    }

    @Override
    public boolean disponible() {
        return disponible;
    }

    @Override
    public Clasificacion clasificar(String modelo, Material material, List<TipoPropuesta> tipos) {
        llamadas.add("CLASIFICAR " + modelo + " docs=" + indices(material));
        materiales.add(material);
        if (fallo != null) {
            throw fallo;
        }
        return new Clasificacion(clasificador.apply(material), USO_CLASIFICAR);
    }

    @Override
    public Extraccion extraer(String modelo, Material material, TipoPropuesta tipo) {
        llamadas.add("EXTRAER " + tipo.clave() + " " + modelo + " docs=" + indices(material));
        materiales.add(material);
        if (fallo != null) {
            throw fallo;
        }
        try {
            String json = extractorPorModelo != null ? extractorPorModelo.apply(modelo) : extractor.apply(material, tipo);
            return new Extraccion(MAPPER.readTree(json), USO_EXTRAER);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("El JSON del test no es válido", e);
        }
    }

    private static List<Integer> indices(Material material) {
        return material.documentos().stream().map(DocumentoParaIa::indice).toList();
    }
}
