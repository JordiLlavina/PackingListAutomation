package com.puntotres.packinglist.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Dónde está el programa de expediciones del ERP (wicketmagaprod) y cuánto se
 * le espera, de application.yml:
 *
 * <pre>
 * expediciones:
 *   magaprod-url: http://192.168.0.8:8080/wicketmagaprod/wicketmagaprod/
 *   tiempo-conexion: 5s
 *   tiempo-peticion: 20s
 * </pre>
 *
 * La URL acaba en barra: las páginas del programa envían sus formularios a
 * una query sobre esa ruta.
 */
@ConfigurationProperties(prefix = "expediciones")
public class ExpedicionesProperties {

    private String magaprodUrl = "http://192.168.0.8:8080/wicketmagaprod/wicketmagaprod/";
    private Duration tiempoConexion = Duration.ofSeconds(5);
    private Duration tiempoPeticion = Duration.ofSeconds(20);

    public String getMagaprodUrl() {
        return magaprodUrl;
    }

    public void setMagaprodUrl(String magaprodUrl) {
        this.magaprodUrl = magaprodUrl;
    }

    public Duration getTiempoConexion() {
        return tiempoConexion;
    }

    public void setTiempoConexion(Duration tiempoConexion) {
        this.tiempoConexion = tiempoConexion;
    }

    public Duration getTiempoPeticion() {
        return tiempoPeticion;
    }

    public void setTiempoPeticion(Duration tiempoPeticion) {
        this.tiempoPeticion = tiempoPeticion;
    }
}
