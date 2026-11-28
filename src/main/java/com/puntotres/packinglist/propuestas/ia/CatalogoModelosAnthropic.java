package com.puntotres.packinglist.propuestas.ia;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.function.UnaryOperator;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;

/**
 * La lista de modelos de la API de Anthropic ({@code GET /v1/models}). Es una
 * consulta de lectura, con la misma clave que las lecturas y sin coste por
 * tokens. El cliente se crea en el primer uso, como en el resto del programa.
 */
public class CatalogoModelosAnthropic implements CatalogoModelosApi {

    private static final Duration ESPERA = Duration.ofSeconds(30);

    private final UnaryOperator<String> entorno;
    private volatile AnthropicClient cliente;

    public CatalogoModelosAnthropic(UnaryOperator<String> entorno) {
        this.entorno = entorno;
    }

    @Override
    public boolean disponible() {
        String clave = entorno.apply("ANTHROPIC_API_KEY");
        return clave != null && !clave.isBlank();
    }

    @Override
    public List<ModeloApi> modelos() {
        return clienteApi().models().list().autoPager().stream()
                .map(modelo -> new ModeloApi(modelo.id(), modelo.displayName(),
                        modelo.createdAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()))
                .toList();
    }

    private AnthropicClient clienteApi() {
        AnthropicClient actual = cliente;
        if (actual != null) {
            return actual;
        }
        synchronized (this) {
            if (cliente == null) {
                cliente = AnthropicOkHttpClient.builder().apiKey(entorno.apply("ANTHROPIC_API_KEY")).timeout(ESPERA)
                        .build();
            }
            return cliente;
        }
    }
}
