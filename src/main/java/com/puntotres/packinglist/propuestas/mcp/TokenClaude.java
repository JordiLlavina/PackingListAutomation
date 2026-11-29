package com.puntotres.packinglist.propuestas.mcp;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * El token con el que una sesión de Claude, en un PC, habla con el programa a
 * nombre de un usuario. Solo se guarda su SHA-256: el token se enseña una vez,
 * al crearlo. No se borra, se revoca, para que el historial siga diciendo
 * desde qué PC se propuso cada cosa.
 */
@Entity
@Table(name = "token_claude")
public class TokenClaude {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    /** El PC donde está configurado, como lo llamó quien lo creó. */
    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private LocalDateTime creado;

    @Column(name = "ultimo_uso")
    private LocalDateTime ultimoUso;

    private LocalDateTime revocado;

    protected TokenClaude() {
        // Constructor para JPA.
    }

    public TokenClaude(Long usuarioId, String nombre, String tokenHash) {
        this.usuarioId = usuarioId;
        this.nombre = nombre;
        this.tokenHash = tokenHash;
        this.creado = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public String getNombre() {
        return nombre;
    }

    public LocalDateTime getCreado() {
        return creado;
    }

    public LocalDateTime getUltimoUso() {
        return ultimoUso;
    }

    public LocalDateTime getRevocado() {
        return revocado;
    }

    public boolean vigente() {
        return revocado == null;
    }

    public void usado(LocalDateTime cuando) {
        this.ultimoUso = cuando;
    }

    public void revocar() {
        if (revocado == null) {
            this.revocado = LocalDateTime.now();
        }
    }
}
