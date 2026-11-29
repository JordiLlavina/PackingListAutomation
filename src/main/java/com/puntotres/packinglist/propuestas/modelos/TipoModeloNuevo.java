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
 * Un modelo nuevo: un artículo que ya llega con la referencia del cliente
 * (las muestras de venta suelen tenerla). Nace en la etapa Muestras, que se
 * puede cambiar al aceptar, y no necesita temporada.
 */
@Component
public class TipoModeloNuevo extends TipoModelo {

    public static final String CLAVE = "MODELO_NUEVO";

    public TipoModeloNuevo(CatalogoClientes clientes, ArchivoTemporadas temporadas, ModeloRepository modelos,
                           Modelos servicio, Documentos documentos, QuienEs quienes, ReferenciasDeModelo referencias) {
        super(clientes, temporadas, modelos, servicio, documentos, quienes, referencias);
    }

    @Override
    public String clave() {
        return CLAVE;
    }

    @Override
    public String nombre() {
        return "Modelo nuevo";
    }

    @Override
    public List<String> palabrasClave() {
        return List.of("modelo", "modelo nuevo", "articulo nuevo", "ficha de modelo", "ficha tecnica de modelo");
    }

    @Override
    public String descripcion() {
        return "La ficha técnica de un MODELO que ya tiene la referencia del cliente (un código como ULL027 o "
                + "UBL012): un bolso, billetero o cinturón que entra en muestras o en producción.";
    }

    @Override
    protected Etapa etapaDePartida() {
        return Etapa.SMS;
    }

    @Override
    protected boolean admiteSinReferencia() {
        return false;
    }

    @Override
    protected String queEs() {
        return "Es un MODELO que ya tiene referencia del cliente.";
    }
}
