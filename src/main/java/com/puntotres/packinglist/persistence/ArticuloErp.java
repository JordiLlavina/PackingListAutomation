package com.puntotres.packinglist.persistence;

import java.time.LocalDateTime;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * Un artículo del ERP (ICSUITE): código y denominación, para autocompletar en
 * la pantalla de expediciones. Ver la V21.
 *
 * <p>Es {@link Persistable} para que importar las veinte mil filas del excel
 * sean veinte mil inserciones y no veinte mil consultas antes de cada una: con
 * la clave puesta a mano, Spring Data no sabe si la fila es nueva.
 */
@Entity
@Table(name = "articulo_erp")
public class ArticuloErp implements Persistable<String> {

    /** De dónde salió la denominación: el excel de ICSUITE o la pantalla del programa. */
    public enum Origen {
        EXCEL, ERP
    }

    @Id
    @Column(name = "codigo", length = 40)
    private String codigo;

    @Column(name = "denominacion", length = 200)
    private String denominacion;

    @Column(name = "origen", length = 10, nullable = false)
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Origen origen;

    @Column(name = "actualizado", nullable = false)
    private LocalDateTime actualizado;

    @Transient
    private boolean nuevo;

    protected ArticuloErp() {
        // Constructor para JPA.
    }

    public ArticuloErp(String codigo, String denominacion, Origen origen) {
        this.codigo = codigo;
        this.denominacion = denominacion;
        this.origen = origen;
        this.actualizado = LocalDateTime.now();
        this.nuevo = true;
    }

    @Override
    public String getId() {
        return codigo;
    }

    @Override
    public boolean isNew() {
        return nuevo;
    }

    @PostLoad
    @PostPersist
    void yaGuardado() {
        this.nuevo = false;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDenominacion() {
        return denominacion;
    }

    public Origen getOrigen() {
        return origen;
    }

    public LocalDateTime getActualizado() {
        return actualizado;
    }

    public void actualizar(String denominacion, Origen origen) {
        this.denominacion = denominacion;
        this.origen = origen;
        this.actualizado = LocalDateTime.now();
    }
}
