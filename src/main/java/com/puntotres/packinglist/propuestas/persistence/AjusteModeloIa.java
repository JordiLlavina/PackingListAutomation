package com.puntotres.packinglist.propuestas.persistence;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * El modelo elegido para una lectura: {@code CLASIFICAR} o la clave de un
 * tipo de propuesta. Sin fila vale el modelo por defecto del yml.
 */
@Entity
@Table(name = "ajuste_modelo_ia")
public class AjusteModeloIa {

    @Id
    @Column(name = "clave", length = 40)
    private String clave;

    @Column(name = "modelo", length = 80, nullable = false)
    private String modelo;

    @Column(name = "cambiado", nullable = false)
    private LocalDateTime cambiado;

    protected AjusteModeloIa() {
        // Constructor para JPA.
    }

    public AjusteModeloIa(String clave, String modelo) {
        this.clave = clave;
        cambiar(modelo);
    }

    public String getClave() {
        return clave;
    }

    public String getModelo() {
        return modelo;
    }

    public LocalDateTime getCambiado() {
        return cambiado;
    }

    public void cambiar(String modelo) {
        this.modelo = modelo;
        this.cambiado = LocalDateTime.now();
    }
}
