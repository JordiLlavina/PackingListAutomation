package com.puntotres.packinglist.web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.puntotres.packinglist.modelos.service.ImagenesDePdf;
import com.puntotres.packinglist.service.cargamodelos.ConstructorLote;
import com.puntotres.packinglist.service.cargamodelos.ConstructorLote.Candidatas;
import com.puntotres.packinglist.service.cargamodelos.EdicionModelo;
import com.puntotres.packinglist.service.cargamodelos.LoteCarga;
import com.puntotres.packinglist.service.cargamodelos.ModeloEnCarga;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga.Cuentas;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga.Progreso;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga.VistaLote;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga.VistaModelo;
import com.puntotres.packinglist.service.corte.LectorFotos;

/**
 * Lo que el panel de un modelo pide al servidor, igual en la carga en batería
 * ({@link CargaModelosController}) que en la edición de un modelo del catálogo
 * ({@link EdicionModeloController}): cada controlador encuentra su lote y le
 * pasa el trabajo a este. Así el mismo {@code carga-modelos.js} sirve a las dos
 * pantallas cambiando solo la base de las rutas.
 *
 * Todo lo que toca el lote se hace con el lote bloqueado: la pantalla manda
 * las peticiones en cola, pero dos pestañas no.
 */
@Component
public class PanelLote {

    /** La respuesta a un cambio en un modelo: el modelo entero, los recuentos y los avisos de lo subido. */
    public record RespuestaModelo(VistaModelo modelo, Cuentas cuentas, Progreso fotos, List<String> avisos) {
    }

    public record EleccionFicha(String loteId, List<String> claves) {
    }

    private final ConstructorLote constructor;
    private final VistasCarga vistas;
    private final ImagenesDePdf imagenesDePdf;

    public PanelLote(ConstructorLote constructor, VistasCarga vistas, ImagenesDePdf imagenesDePdf) {
        this.constructor = constructor;
        this.vistas = vistas;
        this.imagenesDePdf = imagenesDePdf;
    }

    public VistaLote estado(LoteCarga lote) {
        synchronized (lote) {
            return vistas.de(lote);
        }
    }

    public Progreso progreso(LoteCarga lote) {
        return vistas.progreso(lote);
    }

    /** El panel de un modelo, entero, cada vez que cambia un campo. */
    public RespuestaModelo editar(LoteCarga lote, int id, EdicionModelo edicion) {
        synchronized (lote) {
            ModeloEnCarga modelo = modelo(lote, id);
            constructor.aplicar(lote, modelo, edicion);
            return respuesta(lote, modelo, List.of());
        }
    }

    /** Fotos y fichas técnicas subidas desde el panel de un modelo. */
    public RespuestaModelo subir(LoteCarga lote, int id, List<MultipartFile> ficheros) throws IOException {
        synchronized (lote) {
            ModeloEnCarga modelo = modelo(lote, id);
            List<LectorFotos.Fichero> subidos = ficheros.stream()
                    .filter(fichero -> !fichero.isEmpty())
                    .map(fichero -> new LectorFotos.Fichero(fichero.getOriginalFilename(), fichero::getInputStream))
                    .toList();
            if (subidos.isEmpty()) {
                throw new IllegalArgumentException("No has elegido ningún fichero");
            }
            return respuesta(lote, modelo, constructor.anadirFicheros(lote, modelo, subidos));
        }
    }

    /** La foto reducida de un modelo del lote; 404 mientras no esté convertida. */
    public ResponseEntity<byte[]> foto(LoteCarga lote, int id, String fotoId) throws IOException {
        Optional<Path> jpeg;
        synchronized (lote) {
            jpeg = constructor.jpegDe(modelo(lote, id), fotoId);
        }
        if (jpeg.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .body(Files.readAllBytes(jpeg.get()));
    }

    /** La ficha técnica, para abrirla en otra pestaña. Solo PDF: es lo único que el lote guarda como ficha. */
    public ResponseEntity<byte[]> ficha(LoteCarga lote, int id, String fichaId) throws IOException {
        Optional<Path> pdf;
        synchronized (lote) {
            pdf = constructor.pdfDe(modelo(lote, id), fichaId);
        }
        if (pdf.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().build().toString())
                .body(Files.readAllBytes(pdf.get()));
    }

    /** Las imágenes de una ficha técnica, para el emergente donde se eligen. */
    public Candidatas candidatas(LoteCarga lote, int id, String fichaId) throws IOException {
        synchronized (lote) {
            return constructor.candidatas(modelo(lote, id), fichaId);
        }
    }

    public ResponseEntity<byte[]> candidata(String loteId, String clave) {
        return imagenesDePdf.candidata(loteId, clave)
                .map(png -> ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                        .cacheControl(CacheControl.noStore()).body(png))
                .orElse(ResponseEntity.notFound().build());
    }

    /** Lo elegido en el emergente de una ficha técnica: esas, y solo esas, son sus fotos. */
    public RespuestaModelo elegir(LoteCarga lote, int id, String fichaId, EleccionFicha eleccion)
            throws IOException {
        synchronized (lote) {
            ModeloEnCarga modelo = modelo(lote, id);
            constructor.elegirCandidatas(lote, modelo, fichaId, eleccion.loteId(), eleccion.claves());
            return respuesta(lote, modelo, List.of());
        }
    }

    public RespuestaModelo quitarFicha(LoteCarga lote, int id, String fichaId) {
        synchronized (lote) {
            ModeloEnCarga modelo = modelo(lote, id);
            constructor.quitarFicha(modelo, fichaId);
            return respuesta(lote, modelo, List.of());
        }
    }

    RespuestaModelo respuesta(LoteCarga lote, ModeloEnCarga modelo, List<String> avisos) {
        return new RespuestaModelo(vistas.de(lote, modelo), vistas.cuentas(lote), vistas.progreso(lote),
                new ArrayList<>(avisos));
    }

    static ModeloEnCarga modelo(LoteCarga lote, int id) {
        return lote.modelo(id).orElseThrow(() -> new IllegalArgumentException(
                "Ese modelo ya no está en la carga: recarga la página"));
    }
}
