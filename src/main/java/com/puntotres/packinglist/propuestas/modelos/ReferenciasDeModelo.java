package com.puntotres.packinglist.propuestas.modelos;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.service.corte.DocumentosCorteService;
import com.puntotres.packinglist.service.corte.ReferenciaCorte;

/**
 * De la referencia tal como la escribe un cliente a su modelo. Lo que el
 * cliente llama referencia ya lleva la piel dentro ({@code ULL027.AL0103} en
 * AMI, {@code PXCBC-F67008} en APC): es el <b>artículo</b>. El modelo de la
 * app es {@code ULL027} o {@code F67008}, y cómo se parte lo dice la regla de
 * cada cliente, la misma con la que el catálogo da de alta los modelos de un
 * pedido ({@link DocumentosCorteService#reglasDeProduccion}). Sin esto, una
 * ficha técnica con la referencia entera daba de alta un modelo duplicado con
 * la piel en el código, y una orden que la nombrara no encontraba su modelo.
 */
@Component
public class ReferenciasDeModelo {

    private final DocumentosCorteService reglas;
    private final CatalogoClientes clientes;
    private final ModeloRepository modelos;

    public ReferenciasDeModelo(DocumentosCorteService reglas, CatalogoClientes clientes, ModeloRepository modelos) {
        this.reglas = reglas;
        this.clientes = clientes;
        this.modelos = modelos;
    }

    /** El código del modelo dentro de esa referencia, para ese cliente; la misma si su regla no la parte. */
    public String modeloDe(String cliente, String referencia) {
        String limpia = referencia == null ? "" : referencia.strip().toUpperCase(Locale.ROOT);
        if (limpia.isEmpty() || cliente == null || cliente.isBlank()) {
            return limpia;
        }
        ReferenciaCorte partida = reglas.reglasDeProduccion(cliente).partir(limpia);
        return partida.tienePiel() ? partida.modelo() : limpia;
    }

    /**
     * Los modelos que tienen esa referencia: tal cual, del cliente que sea, o
     * partida con la regla de su cliente. Solo coincidencias exactas.
     */
    public List<Modelo> conReferencia(String referencia) {
        String limpia = referencia == null ? "" : referencia.strip().toUpperCase(Locale.ROOT);
        if (limpia.isEmpty()) {
            return List.of();
        }
        Map<Long, Modelo> encontrados = new LinkedHashMap<>();
        modelos.findByCodigo(limpia).forEach(modelo -> encontrados.put(modelo.getId(), modelo));
        for (String cliente : clientes.getClientes().keySet()) {
            String delModelo = modeloDe(cliente, limpia);
            if (!delModelo.equals(limpia)) {
                modelos.findByClienteAndCodigo(cliente, delModelo)
                        .ifPresent(modelo -> encontrados.put(modelo.getId(), modelo));
            }
        }
        return List.copyOf(encontrados.values());
    }
}
