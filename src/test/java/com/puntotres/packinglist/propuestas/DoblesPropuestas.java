package com.puntotres.packinglist.propuestas;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;

import com.puntotres.packinglist.propuestas.correo.BuzonFalso;

/**
 * Los dobles con los que se prueba el núcleo de las propuestas: una IA de
 * mentira en lugar de Claude, un tipo de propuesta que no sabe de pieles y un
 * buzón de correo que no es de Microsoft.
 * Los tests que la importan comparten contexto de Spring (y base de datos):
 * cada uno usa sus propios asuntos y nombres.
 */
@TestConfiguration
public class DoblesPropuestas {

    /** La clave del tipo de mentira. */
    public static final String TIPO = "FALSO";

    /** La clave del tipo de mentira que hace de tipo de la app de modelos: exige usuario y admite el envío directo. */
    public static final String TIPO_APP = "FALSO_APP";

    /** La frase que pide el envío directo de ese tipo. */
    public static final String FRASE_DIRECTA = "cosa directa";

    /** Apunta las entradas que han terminado de procesarse. */
    public static class Terminadas {

        public final List<Long> ids = new CopyOnWriteArrayList<>();

        @EventListener
        public void alTerminar(EntradaProcesada evento) {
            ids.add(evento.entradaId());
        }
    }

    @Bean
    @Primary
    public LectorIaFalso lectorIaFalso() {
        return new LectorIaFalso();
    }

    @Bean
    @Primary
    public TipoFalso tipoFalso() {
        return new TipoFalso(TIPO, "cosa falsa");
    }

    /** Como los tipos de la app de modelos: se acepta con usuario y tiene su frase de envío directo. */
    @Bean
    public TipoFalso tipoFalsoDeLaApp() {
        TipoFalso tipo = new TipoFalso(TIPO_APP, "cosa de la app");
        tipo.exigeUsuario = true;
        tipo.frasesDirectas = List.of(FRASE_DIRECTA);
        return tipo;
    }

    @Bean
    public Terminadas terminadas() {
        return new Terminadas();
    }

    /** El buzón de mentira del canal de correo: ningún test habla con Microsoft. */
    @Bean
    @Primary
    public BuzonFalso buzonFalso() {
        return new BuzonFalso();
    }

    /** Un PDF de verdad, en blanco, con esas páginas. */
    public static byte[] pdf(int paginas) {
        try (PDDocument documento = new PDDocument(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            for (int i = 0; i < paginas; i++) {
                documento.addPage(new PDPage());
            }
            documento.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Espera a que el hilo de las propuestas termine lo que tiene encolado. */
    public static void esperar(ProcesadorEntradas procesador) {
        long limite = System.currentTimeMillis() + 20_000;
        while (procesador.pendientes() > 0) {
            if (System.currentTimeMillis() > limite) {
                throw new IllegalStateException("El hilo de las propuestas no termina");
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }
}
