package com.puntotres.packinglist.propuestas;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.puntotres.packinglist.service.corte.ConversionFotos;
import com.puntotres.packinglist.service.corte.ConversorFotos;
import com.puntotres.packinglist.service.corte.FotoModelo;

/**
 * Deja una imagen que ha llegado a una entrada como la necesita el programa:
 * un JPEG de 1.600 px como mucho, <b>enderezado</b>. Pasa por el conversor de
 * fotos del corte, que es el que ya usa la biblioteca de pieles, y por eso
 * lee también las <b>HEIC</b> del iPhone y aplica la orientación EXIF: una
 * foto de móvil leída a pelo sale tumbada, tanto para el modelo que tiene que
 * leerla como para la ficha en la que acaba guardada.
 *
 * El conversor trabaja con ficheros, así que la imagen pasa por un directorio
 * temporal que se borra al terminar.
 */
@Service
public class ImagenesEntrada {

    private static final Logger LOG = LoggerFactory.getLogger(ImagenesEntrada.class);

    private final ConversorFotos conversor;

    public ImagenesEntrada(ConversorFotos conversor) {
        this.conversor = conversor;
    }

    /** La imagen como JPEG reducido y enderezado; vacío si no es una imagen que se pueda leer. */
    public Optional<byte[]> jpegReducido(String nombre, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return Optional.empty();
        }
        Path directorio = null;
        try {
            directorio = Files.createTempDirectory("propuestas-imagen-");
            // La extensión es lo que le dice al conversor si es una HEIC; solo se copia si es de las normales.
            String extension = nombre != null && nombre.matches("(?i).*\\.[a-z0-9]{1,5}")
                    ? nombre.substring(nombre.lastIndexOf('.')) : ".jpg";
            Path original = directorio.resolve("original" + extension);
            Files.write(original, bytes);
            FotoModelo foto = new FotoModelo("PROPUESTA", nombre == null ? "imagen" : nombre, original);
            ConversionFotos conversion = conversor.convertir(List.of(foto), directorio);
            conversion.esperar();
            Optional<Path> reducida = conversion.reducida(foto);
            return reducida.isPresent() ? Optional.of(Files.readAllBytes(reducida.get())) : Optional.empty();
        } catch (IOException | RuntimeException ilegible) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } finally {
            borrar(directorio);
        }
    }

    private static void borrar(Path directorio) {
        if (directorio == null) {
            return;
        }
        try (Stream<Path> ficheros = Files.walk(directorio)) {
            ficheros.sorted(Comparator.reverseOrder()).forEach(fichero -> {
                try {
                    Files.deleteIfExists(fichero);
                } catch (IOException e) {
                    LOG.debug("No se ha podido borrar {}", fichero);
                }
            });
        } catch (IOException e) {
            LOG.debug("No se ha podido vaciar {}", directorio);
        }
    }
}
