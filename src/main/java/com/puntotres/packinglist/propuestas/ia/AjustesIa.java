package com.puntotres.packinglist.propuestas.ia;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;
import com.puntotres.packinglist.propuestas.PropuestasProperties.Referencia;
import com.puntotres.packinglist.propuestas.TiposPropuesta;
import com.puntotres.packinglist.propuestas.persistence.AjusteModeloIa;
import com.puntotres.packinglist.propuestas.persistence.AjusteModeloIaRepository;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIa;
import com.puntotres.packinglist.propuestas.persistence.LlamadaIaRepository;
import com.puntotres.packinglist.propuestas.persistence.PasoIa;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Qué modelo lee cada cosa, y cuánto cuesta. Hay un ajuste para clasificar
 * ({@link #CLASIFICAR}) y uno por cada tipo de propuesta registrado: un tipo
 * nuevo estrena su fila sin tocar nada de aquí.
 *
 * El coste se enseña de dos formas que no se mezclan: <b>estimado</b> (el
 * email de referencia del yml por el precio del modelo; lo único que hay el
 * primer día) y <b>medido</b> (la media real de las lecturas hechas con ese
 * modelo, con cuántas la respaldan). Las llamadas de una prueba de modelos no
 * cuentan como lecturas.
 */
@Service
public class AjustesIa {

    /** La clave del ajuste del clasificador. Las demás claves son las de los tipos. */
    public static final String CLASIFICAR = "CLASIFICAR";

    static final String NOMBRE_CLASIFICAR = "Clasificar el tipo";

    /** Una lectura con el modelo que tiene elegido y lo que cuesta con cada modelo de la lista. */
    public record FilaAjuste(String clave, String nombre, String modelo, List<CosteModelo> costes) {

        /** El coste del modelo elegido. */
        public CosteModelo elegido() {
            return costes.stream().filter(coste -> coste.modeloId().equals(modelo)).findFirst().orElse(null);
        }

        /** Los de los demás modelos de la lista, para comparar antes de cambiar. */
        public List<CosteModelo> otros() {
            return costes.stream().filter(coste -> !coste.modeloId().equals(modelo)).toList();
        }
    }

    /**
     * Lo que cuesta una lectura con un modelo, en dólares.
     *
     * @param estimado       con el email de referencia; null si el yml no trae referencia de ese paso
     * @param medido         la media de las lecturas reales; null si no hay ninguna
     * @param lecturas       cuántas lecturas reales respaldan la media
     * @param segundosMedios lo que tardan de media; null si no hay ninguna
     */
    public record CosteModelo(String modeloId, String nombre, Double estimado, Double medido, long lecturas,
                              Double segundosMedios) {
    }

    private final PropuestasProperties props;
    private final TiposPropuesta tipos;
    private final AjusteModeloIaRepository ajustes;
    private final LlamadaIaRepository llamadas;

    public AjustesIa(PropuestasProperties props, TiposPropuesta tipos, AjusteModeloIaRepository ajustes,
                     LlamadaIaRepository llamadas) {
        this.props = props;
        this.tipos = tipos;
        this.ajustes = ajustes;
        this.llamadas = llamadas;
    }

    /**
     * El modelo con el que se hace esa lectura: el guardado, si sigue en la
     * lista del yml; si no hay ninguno o ya no está, el de por defecto.
     */
    public String modeloPara(String clave) {
        return ajustes.findById(clave)
                .map(AjusteModeloIa::getModelo)
                .filter(modelo -> props.modelo(modelo).isPresent())
                .orElse(props.getModeloPorDefecto());
    }

    /**
     * Elige el modelo de una lectura. Vale para las lecturas siguientes; lo ya
     * leído no se vuelve a leer.
     *
     * @throws IllegalArgumentException si el modelo no está en la lista del yml
     *                                  o la clave no es la de ninguna lectura
     */
    @Transactional
    public void cambiar(String clave, String modeloId) {
        if (!CLASIFICAR.equals(clave) && tipos.porClave(clave).isEmpty()) {
            throw new IllegalArgumentException("No hay ninguna lectura que se llame " + clave + ".");
        }
        if (modeloId == null || props.modelo(modeloId).isEmpty()) {
            throw new IllegalArgumentException("El modelo " + modeloId + " no está en la lista de los que se pueden "
                    + "elegir.");
        }
        ajustes.findById(clave).ifPresentOrElse(ajuste -> ajuste.cambiar(modeloId),
                () -> ajustes.save(new AjusteModeloIa(clave, modeloId)));
    }

    /** Clasificar primero y después un tipo por fila, cada una con su modelo y sus costes. */
    public List<FilaAjuste> filas() {
        List<LlamadaIa> reales = llamadas.findByPruebaFalse();
        List<FilaAjuste> filas = new ArrayList<>();
        filas.add(fila(CLASIFICAR, NOMBRE_CLASIFICAR, PasoIa.CLASIFICAR, null, reales));
        for (TipoPropuesta tipo : tipos.todos()) {
            filas.add(fila(tipo.clave(), tipo.nombre(), PasoIa.EXTRAER, tipo.clave(), reales));
        }
        return filas;
    }

    /** Lo que costaría el email de referencia de ese paso con ese modelo; null si falta el modelo o la referencia. */
    public Double estimado(String modeloId, PasoIa paso) {
        ModeloIa modelo = props.modelo(modeloId).orElse(null);
        Referencia referencia = props.getReferencia().get(paso);
        if (modelo == null || referencia == null) {
            return null;
        }
        return CosteIa.importe(modelo, new Uso(referencia.getEntrada(), referencia.getSalida(), 0, 0, 0));
    }

    /** Lo que costó esa llamada con los precios de hoy; null si su modelo ya no está en la lista. */
    public Double importe(LlamadaIa llamada) {
        return props.modelo(llamada.getModelo()).map(modelo -> CosteIa.importe(modelo, usoDe(llamada))).orElse(null);
    }

    /** El nombre con que se enseña un modelo; su id si ya no está en la lista. */
    public String nombreDe(String modeloId) {
        return props.modelo(modeloId).map(ModeloIa::getNombre).orElse(modeloId);
    }

    private FilaAjuste fila(String clave, String nombre, PasoIa paso, String tipo, List<LlamadaIa> reales) {
        List<CosteModelo> costes = new ArrayList<>();
        for (ModeloIa modelo : props.getModelos()) {
            List<LlamadaIa> suyas = reales.stream()
                    .filter(llamada -> llamada.getPaso() == paso && Objects.equals(llamada.getTipo(), tipo)
                            && llamada.getModelo().equals(modelo.getId()))
                    .toList();
            Double medido = suyas.isEmpty() ? null
                    : suyas.stream().mapToDouble(llamada -> CosteIa.importe(modelo, usoDe(llamada))).average()
                            .orElse(0);
            Double segundos = suyas.isEmpty() ? null
                    : suyas.stream().mapToDouble(LlamadaIa::getSegundos).average().orElse(0);
            costes.add(new CosteModelo(modelo.getId(), modelo.getNombre(), estimado(modelo.getId(), paso), medido,
                    suyas.size(), segundos));
        }
        return new FilaAjuste(clave, nombre, modeloPara(clave), costes);
    }

    private static Uso usoDe(LlamadaIa llamada) {
        return new Uso(llamada.getTokensEntrada(), llamada.getTokensSalida(), llamada.getTokensCacheLeidos(),
                llamada.getTokensCacheEscritos(), llamada.getSegundos());
    }
}
