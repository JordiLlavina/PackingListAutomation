package com.puntotres.packinglist.propuestas.mcp;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Las direcciones de subida que el MCP da a una sesión de Claude para que
 * mande la ficha técnica y las fotos de una propuesta suya. El protocolo solo
 * lleva texto, y una sesión de Claude no puede copiar los bytes de un PDF en
 * los argumentos de una herramienta; lo que sí puede es ejecutar
 * {@code curl -F "fichero=@ficha.pdf" <dirección>} en el PC de la persona.
 *
 * La sesión no conoce su propio token (va en la configuración de Claude
 * Code, no en la conversación), así que cada dirección lleva su propio código:
 * aleatorio, de una propuesta y un usuario, y que caduca a las
 * {@value #HORAS} horas. Se guardan en memoria: tras reiniciar el programa
 * dejan de valer y la sesión pide otra con {@code subir_documentos}.
 */
@Component
public class SubidasClaude {

    static final int HORAS = 2;
    private static final Duration VIGENCIA = Duration.ofHours(HORAS);

    /** A qué propuesta y de quién es una dirección de subida, y hasta cuándo vale. */
    public record Subida(Long propuestaId, Long usuarioId, Instant caduca) {
    }

    private final Map<String, Subida> abiertas = new ConcurrentHashMap<>();
    private final SecureRandom azar = new SecureRandom();
    private final Clock reloj;

    @Autowired
    public SubidasClaude() {
        this(Clock.systemUTC());
    }

    SubidasClaude(Clock reloj) {
        this.reloj = reloj;
    }

    /** Un código nuevo para subir ficheros a esa propuesta, a nombre de ese usuario. */
    public String abrir(Long propuestaId, Long usuarioId) {
        Instant ahora = reloj.instant();
        abiertas.values().removeIf(subida -> subida.caduca().isBefore(ahora));
        byte[] bytes = new byte[24];
        azar.nextBytes(bytes);
        String codigo = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        abiertas.put(codigo, new Subida(propuestaId, usuarioId, ahora.plus(VIGENCIA)));
        return codigo;
    }

    /** La subida de ese código, si existe y no ha caducado. */
    public Optional<Subida> vigente(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }
        Subida subida = abiertas.get(codigo);
        if (subida == null) {
            return Optional.empty();
        }
        if (subida.caduca().isBefore(reloj.instant())) {
            abiertas.remove(codigo);
            return Optional.empty();
        }
        return Optional.of(subida);
    }
}
