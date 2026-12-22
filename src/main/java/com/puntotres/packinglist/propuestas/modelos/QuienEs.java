package com.puntotres.packinglist.propuestas.modelos;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

/**
 * De «quién acepta» (un id que viene de la sesión de {@code /app}, de un token
 * de Claude o del remitente de un correo) al {@link UsuarioActual} que piden
 * los servicios de la app de modelos. Se vuelve a mirar al usuario en la base
 * cada vez: uno desactivado, o pasado al taller, ya no escribe nada aunque su
 * token o su correo sigan por ahí.
 */
@Component
public class QuienEs {

    private final Usuarios usuarios;

    public QuienEs(Usuarios usuarios) {
        this.usuarios = usuarios;
    }

    /** El usuario, si sigue activo y es de despacho o admin. */
    public Optional<UsuarioActual> siPuede(Long usuarioId) {
        if (usuarioId == null) {
            return Optional.empty();
        }
        return usuarios.porId(usuarioId)
                .filter(usuario -> usuario.isActivo() && usuario.getRol().esDespacho())
                .map(QuienEs::actual);
    }

    /**
     * @throws IllegalArgumentException si no se sabe quién es o ya no puede hacerlo; el mensaje se enseña tal cual
     */
    public UsuarioActual actual(QuienAcepta quien) {
        if (quien == null) {
            throw new IllegalArgumentException("Esto se acepta en la app de modelos, con tu usuario.");
        }
        return siPuede(quien.usuarioId()).orElseThrow(() -> new IllegalArgumentException(
                "Tu usuario ya no puede hacer esto: tiene que estar activo y ser de despacho."));
    }

    /**
     * Como {@link #actual}, pero sin nadie (la pantalla del menú, sin login) es
     * null: se escribe sin usuario. Con alguien, tiene que poder hacerlo.
     */
    public UsuarioActual siSeSabe(QuienAcepta quien) {
        return quien == null ? null : actual(quien);
    }

    public static QuienAcepta de(Usuario usuario) {
        return new QuienAcepta(usuario.getId(), usuario.getNombre());
    }

    private static UsuarioActual actual(Usuario usuario) {
        return new UsuarioActual(usuario.getId(), usuario.getNombre(), usuario.getRol(), null);
    }
}
