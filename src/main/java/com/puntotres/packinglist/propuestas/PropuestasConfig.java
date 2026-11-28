package com.puntotres.packinglist.propuestas;

import java.time.Duration;
import java.util.function.UnaryOperator;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.propuestas.correo.Buzon;
import com.puntotres.packinglist.propuestas.correo.BuzonDesactivado;
import com.puntotres.packinglist.propuestas.correo.BuzonGraph;
import com.puntotres.packinglist.propuestas.ia.CatalogoModelosAnthropic;
import com.puntotres.packinglist.propuestas.ia.CatalogoModelosApi;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.ia.LectorIaClaude;
import com.puntotres.packinglist.propuestas.ia.LectorIaDesactivado;

/**
 * Elige lo accesorio del centro de propuestas según lo que esté configurado:
 * el de verdad si hay con qué, el apagado si no. Sin clave de la IA o sin el
 * buzón la aplicación arranca igual y lo dice en la pantalla; nada falla.
 *
 * Se decide al arrancar: poner una clave pide reiniciar. Los tests sustituyen
 * estos beans por dobles ({@code @Primary}).
 */
@Configuration
public class PropuestasConfig {

    private static final Duration ESPERA_CONEXION = Duration.ofSeconds(10);

    /** Hasta que Microsoft contesta: bajar un adjunto de 25 MB tarda, pero no minutos. */
    private static final Duration ESPERA_BUZON = Duration.ofMinutes(2);

    /**
     * El lector de IA: Claude si hay {@code ANTHROPIC_API_KEY}, la misma clave
     * que usan la extracción por imágenes y la conversión del excel del
     * taller. Con {@code propuestas.ia.activa: false} (el perfil de los tests)
     * siempre el apagado, aunque la máquina tenga la clave: ningún contexto de
     * test puede llamar a Claude.
     */
    @Bean
    public LectorIa lectorIa(PropuestasProperties props, ObjectMapper mapper) {
        return lector(props, mapper, System::getenv);
    }

    /**
     * El buzón del canal de correo: el de Microsoft Graph si están sus cuatro
     * valores ({@code BUZON_*}) y el canal no está apagado; si no, ninguno, y
     * la bandeja dice que la entrada por correo no está configurada.
     */
    @Bean
    public Buzon buzon(PropuestasProperties props, RestClient.Builder builder) {
        if (!props.getCorreo().configurado()) {
            return new BuzonDesactivado();
        }
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(ESPERA_CONEXION);
        fabrica.setReadTimeout(ESPERA_BUZON);
        return new BuzonGraph(builder.requestFactory(fabrica), props.getCorreo());
    }

    /**
     * A quién se le pregunta qué modelos existen, para el aviso de modelos
     * nuevos: la API de Anthropic, con la misma clave que las lecturas. Sin
     * clave no hay a quién preguntar y no hay aviso.
     */
    @Bean
    public CatalogoModelosApi catalogoModelosApi() {
        return new CatalogoModelosAnthropic(System::getenv);
    }

    /** El lector según las variables de entorno que se le den; aparte para poder probarlo. */
    static LectorIa lector(PropuestasProperties props, ObjectMapper mapper, UnaryOperator<String> entorno) {
        if (!props.getIa().isActiva()) {
            return new LectorIaDesactivado();
        }
        LectorIaClaude claude = new LectorIaClaude(props.getIa().getEsfuerzo(), mapper, entorno);
        return claude.disponible() ? claude : new LectorIaDesactivado();
    }
}
