package com.puntotres.packinglist.service.expediciones;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.puntotres.packinglist.persistence.ArticuloErp;
import com.puntotres.packinglist.persistence.ArticuloErpRepository;
import com.puntotres.packinglist.service.expediciones.BuscadorArticulos.Sugerencia;

/**
 * El catálogo de artículos del ERP para autocompletar en /expediciones.
 *
 * <p>Se llena con el excel de ICSUITE, que se queda viejo con el tiempo: por
 * eso un código que contesta el programa de expediciones y no estaba se
 * aprende solo ({@link #aprender}), con la descripción que da el ERP
 * (recortada a unos 35 caracteres). Lo aprendido nunca pisa lo del excel, y
 * el excel sí pisa lo aprendido.
 *
 * <p>La búsqueda va en memoria ({@link BuscadorArticulos}); el índice se
 * rehace perezosamente después de cada cambio.
 */
@Service
public class CatalogoArticulosErp {

    public static final int MAX_SUGERENCIAS = 20;

    /**
     * @param nuevos       códigos que no estaban
     * @param actualizados códigos cuya denominación ha cambiado (o era la recortada del ERP)
     * @param iguales      códigos que ya estaban tal cual
     */
    public record ResultadoImportacion(int nuevos, int actualizados, int iguales, int fechas, int repetidos,
            int otrosSaltados, List<String> avisos) {

        public int leidos() {
            return nuevos + actualizados + iguales;
        }
    }

    private final ArticuloErpRepository repositorio;
    private volatile BuscadorArticulos buscador;

    public CatalogoArticulosErp(ArticuloErpRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional
    public ResultadoImportacion importar(InputStream excel) throws IOException {
        LectorArticulosExcel.Lectura lectura = new LectorArticulosExcel().leer(excel);
        Map<String, ArticuloErp> existentes = new HashMap<>();
        for (ArticuloErp a : repositorio.findAll()) {
            existentes.put(a.getCodigo(), a);
        }
        List<ArticuloErp> cambios = new ArrayList<>();
        int nuevos = 0;
        int actualizados = 0;
        int iguales = 0;
        for (Map.Entry<String, String> fila : lectura.articulos().entrySet()) {
            String denominacion = fila.getValue().isEmpty() ? null : fila.getValue();
            ArticuloErp existente = existentes.get(fila.getKey());
            if (existente == null) {
                cambios.add(new ArticuloErp(fila.getKey(), denominacion, ArticuloErp.Origen.EXCEL));
                nuevos++;
            } else if (existente.getOrigen() != ArticuloErp.Origen.EXCEL
                    || !java.util.Objects.equals(existente.getDenominacion(), denominacion)) {
                existente.actualizar(denominacion, ArticuloErp.Origen.EXCEL);
                cambios.add(existente);
                actualizados++;
            } else {
                iguales++;
            }
        }
        repositorio.saveAll(cambios);
        olvidarIndice();
        return new ResultadoImportacion(nuevos, actualizados, iguales, lectura.fechas(), lectura.repetidos(),
                lectura.otrosSaltados(), lectura.avisos());
    }

    /** Apunta un artículo que ha contestado el ERP, solo si el código no estaba. */
    @Transactional
    public void aprender(String codigo, String descripcion) {
        aprenderTodos(List.of(new Sugerencia(codigo, descripcion)));
    }

    @Transactional
    public void aprenderTodos(Collection<Sugerencia> articulos) {
        List<ArticuloErp> nuevos = new ArrayList<>();
        java.util.Set<String> vistos = new java.util.HashSet<>();
        for (Sugerencia s : articulos) {
            String codigo = s.codigo() == null ? "" : s.codigo().trim();
            String descripcion = s.denominacion() == null ? "" : s.denominacion().trim();
            if (codigo.isEmpty() || descripcion.isEmpty() || codigo.length() > LectorArticulosExcel.MAX_CODIGO
                    || !vistos.add(codigo) || repositorio.existsById(codigo)) {
                continue;
            }
            nuevos.add(new ArticuloErp(codigo, recortar(descripcion), ArticuloErp.Origen.ERP));
        }
        if (!nuevos.isEmpty()) {
            repositorio.saveAll(nuevos);
            olvidarIndice();
        }
    }

    public List<Sugerencia> buscar(String consulta) {
        return buscador().buscar(consulta, MAX_SUGERENCIAS);
    }

    /**
     * El código que se manda al ERP: el del catálogo si lo tecleado es uno de
     * ellos sin mirar mayúsculas, y si no, lo tecleado en mayúsculas (los
     * códigos del ERP lo están).
     */
    public String codigoParaErp(String tecleado) {
        String limpio = tecleado == null ? "" : tecleado.trim();
        return buscador().codigoExacto(limpio).orElse(limpio.toUpperCase(java.util.Locale.ROOT));
    }

    public int total() {
        return buscador().tamano();
    }

    public LocalDateTime ultimaImportacion() {
        return repositorio.ultimaImportacion();
    }

    public long aprendidosDelErp() {
        return repositorio.countByOrigen(ArticuloErp.Origen.ERP);
    }

    private BuscadorArticulos buscador() {
        BuscadorArticulos actual = buscador;
        if (actual == null) {
            List<Sugerencia> todos = repositorio.findAll().stream()
                    .map(a -> new Sugerencia(a.getCodigo(), a.getDenominacion()))
                    .toList();
            actual = new BuscadorArticulos(todos);
            buscador = actual;
        }
        return actual;
    }

    /**
     * El índice se rehace al leerlo después del commit: borrarlo antes dejaría
     * que otra petición lo reconstruyera con los datos de antes del cambio.
     */
    private void olvidarIndice() {
        buscador = null;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    buscador = null;
                }
            });
        }
    }

    private static String recortar(String texto) {
        return texto.length() > LectorArticulosExcel.MAX_DENOMINACION
                ? texto.substring(0, LectorArticulosExcel.MAX_DENOMINACION)
                : texto;
    }
}
