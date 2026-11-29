package com.puntotres.packinglist.propuestas.modelos;

import java.util.List;

import org.springframework.stereotype.Component;

import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.modelos.service.Documentos;
import com.puntotres.packinglist.modelos.service.Modelos;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.Etapa;
import com.puntotres.packinglist.persistence.ModeloRepository;

/**
 * Un prototipo: un artículo que el cliente todavía no ha bautizado con su
 * referencia. Se conoce por el nombre de prototipo que le da el cliente
 * («PROTO A») dentro de una temporada, y nace en la etapa Prototipo. Cuando el
 * cliente le dé referencia se le asigna en su ficha, como a cualquier otro.
 */
@Component
public class TipoPrototipo extends TipoModelo {

    public static final String CLAVE = "PROTOTIPO";

    public TipoPrototipo(CatalogoClientes clientes, ArchivoTemporadas temporadas, ModeloRepository modelos,
                         Modelos servicio, Documentos documentos, QuienEs quienes, ReferenciasDeModelo referencias) {
        super(clientes, temporadas, modelos, servicio, documentos, quienes, referencias);
    }

    @Override
    public String clave() {
        return CLAVE;
    }

    @Override
    public String nombre() {
        return "Prototipo";
    }

    @Override
    public List<String> palabrasClave() {
        return List.of("prototipo", "proto", "prototipo nuevo", "ficha de prototipo");
    }

    @Override
    public String descripcion() {
        return "La ficha técnica o el encargo de un PROTOTIPO: un bolso, billetero o cinturón nuevo que el cliente "
                + "pide desarrollar y que todavía no tiene su referencia definitiva; se le llama por un nombre "
                + "provisional (PROTO A, BAG 3) dentro de una temporada.";
    }

    @Override
    protected Etapa etapaDePartida() {
        return Etapa.PROTOTIPO;
    }

    @Override
    protected boolean admiteSinReferencia() {
        return true;
    }

    @Override
    protected String queEs() {
        return "Es un PROTOTIPO: lo normal es que todavía no tenga referencia del cliente y se le llame por un "
                + "nombre provisional.";
    }
}
