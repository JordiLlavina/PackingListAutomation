package com.puntotres.packinglist.service.expediciones;

import java.net.URI;

import org.springframework.stereotype.Component;

import com.puntotres.packinglist.config.ExpedicionesProperties;

/**
 * Crea una conexión nueva al programa del ERP, con su propio transporte (y por
 * tanto su propia cookie de sesión). Los tests de la capa web la sustituyen
 * por una que contesta con las páginas de ejemplo.
 */
@Component
public class FabricaConexionesMagaprod {

    private final ExpedicionesProperties propiedades;

    public FabricaConexionesMagaprod(ExpedicionesProperties propiedades) {
        this.propiedades = propiedades;
    }

    public ConexionMagaprod nueva() {
        return new ConexionMagaprod(
                new TransporteHttpMagaprod(propiedades.getTiempoConexion(), propiedades.getTiempoPeticion()),
                URI.create(propiedades.getMagaprodUrl()));
    }
}
