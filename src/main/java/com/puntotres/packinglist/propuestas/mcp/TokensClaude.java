package com.puntotres.packinglist.propuestas.mcp;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.propuestas.modelos.QuienEs;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

/**
 * Los tokens con los que las sesiones de Claude entran al MCP. Uno por
 * usuario y PC: «quedar a nombre del usuario configurado en ese PC» es
 * exactamente esto. Lo crea el admin en la pestaña «Usuarios» de la app de
 * modelos, se enseña una sola vez y en la base solo queda su SHA-256, como la
 * cookie de los aparatos del taller.
 *
 * Un token vale mientras no se revoque <b>y</b> su usuario siga activo y sea
 * de despacho o admin: se vuelve a mirar en cada petición, así que desactivar
 * a alguien corta también a su Claude.
 */
@Service
public class TokensClaude {

    /** Con qué empieza un token: para reconocerlo de un vistazo en un fichero de configuración. */
    public static final String PREFIJO = "ptc_";

    private static final int LARGO_NOMBRE = 120;
    /** El último uso se apunta como mucho cada tanto: una conversación hace decenas de llamadas seguidas. */
    private static final Duration CADA_CUANTO_SE_APUNTA = Duration.ofMinutes(5);

    private final TokenClaudeRepository tokens;
    private final Usuarios usuarios;
    private final QuienEs quienes;
    private final SecureRandom azar = new SecureRandom();

    public TokensClaude(TokenClaudeRepository tokens, Usuarios usuarios, QuienEs quienes) {
        this.tokens = tokens;
        this.usuarios = usuarios;
        this.quienes = quienes;
    }

    /** Un token recién creado: el único momento en que se conoce su texto. */
    public record Creado(Long id, String token) {
    }

    /** Un token en la lista del admin: de quién es, en qué PC y cómo está. */
    public record Vista(Long id, Long usuarioId, String usuario, String nombre, LocalDateTime creado,
                        LocalDateTime ultimoUso, LocalDateTime revocado) {
    }

    /**
     * @throws IllegalArgumentException si falta el nombre del PC o el usuario no es uno activo de despacho o admin
     */
    @Transactional
    public Creado crear(Long usuarioId, String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("Di en qué PC se va a usar (por ejemplo «PC de Marta»).");
        }
        if (quienes.siPuede(usuarioId).isEmpty()) {
            throw new IllegalArgumentException("El usuario tiene que estar activo y ser de despacho o admin.");
        }
        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        String token = PREFIJO + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String recortado = nombre.strip();
        TokenClaude guardado = tokens.save(new TokenClaude(usuarioId, recortado.length() <= LARGO_NOMBRE ? recortado
                : recortado.substring(0, LARGO_NOMBRE), resumen(token)));
        return new Creado(guardado.getId(), token);
    }

    /** De quién es ese token, si vale ahora mismo. */
    @Transactional
    public Optional<QuienAcepta> deQuien(String token) {
        if (token == null || !token.startsWith(PREFIJO)) {
            return Optional.empty();
        }
        TokenClaude encontrado = tokens.findByTokenHash(resumen(token)).filter(TokenClaude::vigente).orElse(null);
        if (encontrado == null) {
            return Optional.empty();
        }
        Optional<QuienAcepta> quien = quienes.siPuede(encontrado.getUsuarioId())
                .map(actual -> new QuienAcepta(actual.id(), actual.nombre()));
        LocalDateTime ahora = LocalDateTime.now();
        if (quien.isPresent() && (encontrado.getUltimoUso() == null
                || encontrado.getUltimoUso().plus(CADA_CUANTO_SE_APUNTA).isBefore(ahora))) {
            encontrado.usado(ahora);
        }
        return quien;
    }

    @Transactional
    public void revocar(Long id) {
        tokens.findById(id).orElseThrow(() -> new IllegalArgumentException("Ese token ya no existe.")).revocar();
    }

    @Transactional(readOnly = true)
    public List<Vista> lista() {
        return tokens.findAllByOrderByIdDesc().stream()
                .map(token -> new Vista(token.getId(), token.getUsuarioId(), usuarios.porId(token.getUsuarioId())
                        .map(Usuario::getNombre).orElse("—"), token.getNombre(), token.getCreado(),
                        token.getUltimoUso(), token.getRevocado()))
                .toList();
    }

    private static String resumen(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Esta máquina no tiene SHA-256", e);
        }
    }
}
