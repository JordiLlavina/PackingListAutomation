package com.puntotres.packinglist.propuestas.persistence;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un modelo que la API de Anthropic ofrece y que no está en la lista del
 * programa. Se guarda para avisar una sola vez de cada uno: el aviso sale en
 * los ajustes de la IA hasta que alguien lo da por visto. Estar aquí no lo
 * hace elegible: para eso hay que añadirlo al yml con su precio.
 */
@Entity
@Table(name = "modelo_ia_detectado")
public class ModeloIaDetectado {

    @Id
    @Column(name = "id", length = 120)
    private String id;

    @Column(name = "nombre", length = 200)
    private String nombre;

    @Column(name = "publicado")
    private LocalDateTime publicado;

    @Column(name = "detectado", nullable = false)
    private LocalDateTime detectado;

    @Column(name = "visto", nullable = false)
    private boolean visto;

    protected ModeloIaDetectado() {
        // Constructor para JPA.
    }

    public ModeloIaDetectado(String id, String nombre, LocalDateTime publicado) {
        this.id = id;
        this.nombre = nombre;
        this.publicado = publicado;
        this.detectado = LocalDateTime.now();
        this.visto = false;
    }

    public String getId() {
        return id;
    }

    public String getNombre() {
        return nombre == null || nombre.isBlank() ? id : nombre;
    }

    public LocalDateTime getPublicado() {
        return publicado;
    }

    public LocalDateTime getDetectado() {
        return detectado;
    }

    public boolean isVisto() {
        return visto;
    }

    public void darPorVisto() {
        this.visto = true;
    }
}
