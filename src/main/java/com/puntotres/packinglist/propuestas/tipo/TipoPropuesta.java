package com.puntotres.packinglist.propuestas.tipo;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;

/**
 * Un tipo de cosa que la IA puede proponer dar de alta (una ficha de piel, más
 * adelante un prototipo o una orden al taller). El núcleo de las propuestas no
 * sabe de pieles ni de modelos: cada tipo dice qué extraer, cómo casar lo
 * extraído con lo que ya existe, cómo se revisa y qué hace «aceptar». Añadir
 * un tipo es escribir un bean que implemente esto; ni el núcleo ni los canales
 * se tocan.
 *
 * <b>Tiene que ser un bean de Spring</b>: un tipo sin su anotación compila,
 * pasa sus tests unitarios y no existe en la aplicación ({@code TiposRegistradosTest}
 * lo comprueba por el contenedor).
 *
 * El reparto es el de la conversión del excel del taller: el modelo LEE y
 * copia; Java ({@link #casar}) decide todo lo que el modelo tiene prohibido
 * —convertir unidades, elegir un proveedor, decir si algo ya existe—; y una
 * persona confirma ({@link #aceptar}).
 */
public interface TipoPropuesta {

    /** Estable: se guarda en la base ({@code FICHA_PIEL}). */
    String clave();

    /** Como se enseña en la pantalla («Ficha de piel»). */
    String nombre();

    /** Lo que, escrito como primera línea encima de un reenvío, fija este tipo sin preguntar a la IA. */
    List<String> palabrasClave();

    /** Una o dos frases de cuándo un documento es de este tipo: lo que lee el clasificador. */
    String descripcion();

    /** Las instrucciones de este tipo para el modelo, con las listas cerradas que necesite. */
    String instrucciones();

    /**
     * El JSON Schema de la respuesta: un objeto con {@code elementos}, una
     * lista; cada elemento lleva {@code documentos}, los números (desde 1) de
     * los documentos de los que sale. Solo los números admiten {@code null}:
     * la API limita a 16 los campos con unión de tipos.
     */
    String esquema();

    /** El formulario en blanco: para rellenarlo a mano cuando no hay IA o no ha encontrado nada. */
    ObjectNode datosVacios();

    /** De un elemento extraído a los datos de la propuesta y sus avisos, mirando lo que ya existe. */
    Casado casar(JsonNode elemento, ContextoEntrada contexto);

    /** Vuelve a mirar lo que existe hoy (al abrir el detalle): una piel creada entretanto pasa a ser una actualización. */
    ObjectNode refrescar(ObjectNode datos);

    /** El fragmento de Thymeleaf con el formulario de revisión ({@code plantilla :: fragmento}). */
    String fragmento();

    /** Lo que ese fragmento necesita además de los datos (listas de valores, lo que hay guardado…). */
    Map<String, Object> modeloDeRevision(ObjectNode datos);

    /**
     * Escribe en el sistema lo que la persona ha aceptado. Todo o nada: corre
     * dentro de la transacción de quien llama.
     *
     * @return a dónde ha ido ({@code ficha_piel:12}), para enlazarlo
     * @throws IllegalArgumentException si un dato no vale; el mensaje se enseña tal cual
     * @throws IllegalStateException    si lo que hay ya no permite aceptar (alguien creó eso entretanto)
     */
    String aceptar(ObjectNode datos, List<DocumentoEntrada> documentos, List<FotoElegida> fotos);

    /** La dirección de lo que creó una propuesta aceptada, a partir de su resultado. */
    String enlace(String resultado);

    /** Si al aceptar se pueden elegir fotos entre las imágenes de la entrada. */
    boolean admiteFotos();
}
