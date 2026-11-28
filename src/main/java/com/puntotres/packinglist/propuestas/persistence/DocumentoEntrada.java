package com.puntotres.packinglist.propuestas.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un adjunto de una entrada, tal como llegó. Se guardan todos, se lean o no:
 * son el original del que salen los datos. Sin {@code @Lob}: la columna es
 * {@code bytea}.
 */
@Entity
@Table(name = "documento_entrada")
public class DocumentoEntrada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "entrada_id", nullable = false)
    private Long entradaId;

    @Column(name = "nombre", length = 255, nullable = false)
    private String nombre;

    @Column(name = "mime", length = 120)
    private String mime;

    @Column(name = "tamano", nullable = false)
    private int tamano;

    @Column(name = "contenido", nullable = false)
    private byte[] contenido;

    protected DocumentoEntrada() {
        // Constructor para JPA.
    }

    public DocumentoEntrada(Long entradaId, String nombre, String mime, byte[] contenido) {
        this.entradaId = entradaId;
        this.nombre = nombre;
        this.mime = mime;
        this.contenido = contenido;
        this.tamano = contenido.length;
    }

    public Long getId() {
        return id;
    }

    public Long getEntradaId() {
        return entradaId;
    }

    public String getNombre() {
        return nombre;
    }

    public String getMime() {
        return mime == null ? "" : mime;
    }

    public int getTamano() {
        return tamano;
    }

    public byte[] getContenido() {
        return contenido;
    }
}
