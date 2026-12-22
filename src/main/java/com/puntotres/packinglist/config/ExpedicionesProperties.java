package com.puntotres.packinglist.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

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
 *   cajas-mas-usadas: [60 x 40 x 40, 35 x 35 x 30, ...]   # opcional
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
    /**
     * Las cajas que más se usan: salen las primeras del desplegable de tipo
     * de caja. Se reconocen por las tres medidas en el mismo orden, como sea
     * que las escriba el ERP.
     */
    private List<String> cajasMasUsadas = new ArrayList<>(List.of(
            "60 x 40 x 40", "35 x 35 x 30", "70 x 60 x 20", "160 x 30 x 30", "45 x 35 x 35", "90 x 40 x 30"));

    public List<String> getCajasMasUsadas() {
        return cajasMasUsadas;
    }

    public void setCajasMasUsadas(List<String> cajasMasUsadas) {
        this.cajasMasUsadas = cajasMasUsadas;
    }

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
