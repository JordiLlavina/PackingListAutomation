package com.puntotres.packinglist.propuestas.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Qué documento de la entrada es de qué propuesta. Un documento puede servir a
 * varias (una lista de precios con seis pieles da seis propuestas del mismo PDF).
 */
@Entity
@Table(name = "propuesta_documento")
public class PropuestaDocumento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "propuesta_id", nullable = false)
    private Long propuestaId;

    @Column(name = "documento_id", nullable = false)
    private Long documentoId;

    protected PropuestaDocumento() {
        // Constructor para JPA.
    }

    public PropuestaDocumento(Long propuestaId, Long documentoId) {
        this.propuestaId = propuestaId;
        this.documentoId = documentoId;
    }

    public Long getId() {
        return id;
    }

    public Long getPropuestaId() {
        return propuestaId;
    }

    public Long getDocumentoId() {
        return documentoId;
    }
}
