package com.puntotres.packinglist.propuestas.ia;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;
import com.puntotres.packinglist.propuestas.ia.CatalogoModelosApi.ModeloApi;
import com.puntotres.packinglist.propuestas.persistence.ModeloIaDetectado;
import com.puntotres.packinglist.propuestas.persistence.ModeloIaDetectadoRepository;

/**
 * Avisa de que hay modelos nuevos en la API. <b>Solo avisa: no activa
 * ninguno.</b> Una vez al día (y medio minuto después de arrancar) pregunta
 * qué modelos existen; uno que no está en la lista del yml y es más reciente
 * que los que sí están sale en una línea de los ajustes de la IA hasta que
 * alguien lo da por visto.
 *
 * No entra solo en el desplegable por dos motivos. La API dice que el modelo
 * existe, pero <b>no su precio</b>: sin él, la columna de coste mentiría. Y un
 * modelo nuevo puede <b>no aceptar la misma petición</b> (entre los de hoy ya
 * cambian el razonamiento y el uso forzado de herramientas): elegido a ciegas,
 * dejaría todas las lecturas en error. Añadirlo es una entrada en
 * {@code propuestas.modelos} y probarlo en la pantalla de ajustes.
 *
 * La misma consulta sirve al revés: un modelo de la lista que la API ya no
 * ofrece se dice antes de que falle una lectura.
 *
 * <b>Accesorio</b>: sin clave, con la consulta apagada o si falla, no hay
 * aviso y nada más cambia. No lanza nunca.
 */
@Service
public class ModelosNuevos {

    private static final Logger LOG = LoggerFactory.getLogger(ModelosNuevos.class);

    private final CatalogoModelosApi api;
    private final PropuestasProperties props;
    private final ModeloIaDetectadoRepository detectados;

    /** Los de la lista del yml que la API no ofrecía en la última consulta que salió bien. */
    private volatile List<String> desaparecidos = List.of();

    public ModelosNuevos(CatalogoModelosApi api, PropuestasProperties props, ModeloIaDetectadoRepository detectados) {
        this.api = api;
        this.props = props;
        this.detectados = detectados;
    }

    /** La vuelta programada: medio minuto después de arrancar y, luego, una vez al día. */
    @Scheduled(initialDelay = 30_000, fixedDelay = 86_400_000)
    public void tarea() {
        if (props.getModelosNuevos().isActivo() && api.disponible()) {
            revisar();
        }
    }

    /** Pregunta a la API y apunta lo que haya cambiado. No lanza: si la consulta falla, todo se queda como estaba. */
    public void revisar() {
        List<ModeloApi> ofrecidos;
        try {
            ofrecidos = api.modelos();
        } catch (RuntimeException e) {
            LOG.warn("No se ha podido preguntar a la API qué modelos existen: {}", e.getMessage());
            return;
        }
        if (ofrecidos == null || ofrecidos.isEmpty()) {
            return;
        }
        try {
            Set<String> enLaLista = props.getModelos().stream().map(ModeloIa::getId).collect(Collectors.toSet());
            Set<String> enLaApi = ofrecidos.stream().map(ModeloApi::id).collect(Collectors.toSet());
            desaparecidos = props.getModelos().stream().map(ModeloIa::getId)
                    .filter(id -> !enLaApi.contains(id)).toList();

            // «Nuevo» es más reciente que el más reciente de los que ya se usan: los
            // modelos anteriores que nunca se añadieron no son una novedad.
            LocalDateTime elMasReciente = ofrecidos.stream()
                    .filter(modelo -> enLaLista.contains(modelo.id()) && modelo.publicado() != null)
                    .map(ModeloApi::publicado).max(LocalDateTime::compareTo).orElse(null);
            if (elMasReciente == null) {
                return;
            }
            for (ModeloApi modelo : ofrecidos) {
                if (!enLaLista.contains(modelo.id()) && modelo.publicado() != null
                        && modelo.publicado().isAfter(elMasReciente) && !detectados.existsById(modelo.id())) {
                    detectados.save(new ModeloIaDetectado(modelo.id(), modelo.nombre(), modelo.publicado()));
                    LOG.info("Hay un modelo nuevo en la API: {} ({})", modelo.nombre(), modelo.id());
                }
            }
        } catch (RuntimeException e) {
            LOG.warn("No se ha podido apuntar los modelos nuevos de la API", e);
        }
    }

    /** Los modelos nuevos de los que todavía hay que avisar: sin dar por vistos y que siguen sin estar en la lista. */
    public List<ModeloIaDetectado> porVer() {
        return detectados.findByVistoFalseOrderByPublicadoDesc().stream()
                .filter(modelo -> props.modelo(modelo.getId()).isEmpty())
                .toList();
    }

    /** Da por visto el aviso de un modelo: no vuelve a salir. */
    @Transactional
    public void visto(String id) {
        detectados.findById(id).ifPresent(ModeloIaDetectado::darPorVisto);
    }

    /** Los modelos de la lista del yml que la API ya no ofrece: una lectura que los use quedará en error. */
    public List<String> desaparecidos() {
        return desaparecidos;
    }
}
