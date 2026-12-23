package com.puntotres.packinglist.propuestas;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Service;

import com.puntotres.packinglist.modelos.api.dto.CandidataImagen;
import com.puntotres.packinglist.modelos.service.ImagenesDePdf;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntradaRepository;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;
import com.puntotres.packinglist.service.corte.ReductorImagen;

/**
 * Las imágenes entre las que se pueden elegir las fotos al aceptar una
 * propuesta: las adjuntas a la entrada y las <b>incrustadas</b> en sus PDF (la
 * foto de la piel suele ir dentro de la ficha técnica). Las saca Java, no la
 * IA: no cuesta nada.
 *
 * <b>Ninguna entra sin elegirla</b>: un correo arrastra logos y firmas, y la
 * regla de la casa es que una foto dudosa no se guarda sola. Las páginas
 * pintadas de un PDF no se ofrecen: una página de ficha no es una foto.
 *
 * Las adjuntas pasan por {@link ImagenesEntrada}, como las fotos de la
 * biblioteca: se leen las HEIC del móvil y se guardan enderezadas. Las de los
 * PDF las extrae {@link ImagenesDePdf}, que las deja media hora en disco: por
 * eso se sacan al abrir el detalle y no al leer la entrada, y lo marcado se
 * convierte a JPEG al aceptar, <b>antes</b> de abrir la transacción.
 */
@Service
public class FotosCandidatas {

    /** El origen que {@link ImagenesDePdf} pone a una imagen incrustada (a una página pintada le pone «página N»). */
    private static final String INCRUSTADA = "imagen";

    private static final String DE_DOCUMENTO = "doc:";
    private static final String DE_PDF = "pdf:";

    /** Una imagen que se puede marcar. La {@code clave} es lo que vuelve al aceptar. */
    public record Candidata(String clave, String url, int ancho, int alto, String origen) {
    }

    private final PropuestaIaRepository propuestas;
    private final DocumentoEntradaRepository documentos;
    private final ImagenesDePdf imagenesDePdf;
    private final ImagenesEntrada imagenes;
    private final TiposPropuesta tipos;

    public FotosCandidatas(PropuestaIaRepository propuestas, DocumentoEntradaRepository documentos,
                           ImagenesDePdf imagenesDePdf, ImagenesEntrada imagenes, TiposPropuesta tipos) {
        this.tipos = tipos;
        this.propuestas = propuestas;
        this.documentos = documentos;
        this.imagenesDePdf = imagenesDePdf;
        this.imagenes = imagenes;
    }

    /**
     * Las imágenes de la entrada de esa propuesta: las adjuntas de
     * {@value ProcesadorEntradas#LADO_MINIMO_IMAGEN} px o más y las
     * incrustadas en cada PDF. Si el tipo de la propuesta lo pide
     * ({@link TipoPropuesta#fotosDePaginas}), también cada página pintada: la
     * ficha técnica de un modelo suele ser dibujo vectorial, sin imagen dentro.
     * Un PDF o una imagen que no se deja leer no aporta ninguna y no rompe la
     * lista.
     */
    public List<Candidata> de(Long propuestaId) {
        return de(propuestaId, documento -> true);
    }

    /**
     * Las de un solo documento de la entrada: las de un PDF se eligen en su
     * emergente, con «Elegir sus fotos» al lado de su enlace, como en la carga
     * de modelos en batería. Un documento que no es de la entrada de esta
     * propuesta no da ninguna.
     */
    public List<Candidata> delDocumento(Long propuestaId, Long documentoId) {
        return de(propuestaId, documento -> documento.getId().equals(documentoId));
    }

    /** Solo las imágenes adjuntas, sin abrir ningún PDF: las que se ofrecen directamente entre las fotos. */
    public List<Candidata> adjuntas(Long propuestaId) {
        return de(propuestaId, documento -> !ProcesadorEntradas.esPdf(documento));
    }

    private List<Candidata> de(Long propuestaId, Predicate<DocumentoEntrada> cuales) {
        PropuestaIa propuesta = propuestas.findById(propuestaId).orElse(null);
        if (propuesta == null) {
            return List.of();
        }
        boolean conPaginas = tipos.porClave(propuesta.getTipo()).map(TipoPropuesta::fotosDePaginas).orElse(false);
        List<Candidata> candidatas = new ArrayList<>();
        for (DocumentoEntrada documento : documentos.findByEntradaIdOrderById(propuesta.getEntradaId())) {
            if (!cuales.test(documento)) {
                continue;
            }
            if (ProcesadorEntradas.esPdf(documento)) {
                candidatas.addAll(delPdf(documento, conPaginas));
            } else if (ProcesadorEntradas.esImagen(documento)) {
                BufferedImage imagen = imagenes.jpegReducido(documento.getNombre(), documento.getContenido())
                        .map(FotosCandidatas::leer).orElse(null);
                if (imagen != null && Math.min(imagen.getWidth(), imagen.getHeight())
                        >= ProcesadorEntradas.LADO_MINIMO_IMAGEN) {
                    // Se enseña la convertida y no el original: una HEIC no la pinta el navegador.
                    candidatas.add(new Candidata(DE_DOCUMENTO + documento.getId(),
                            "/propuestas/documento/" + documento.getId() + "/jpeg", imagen.getWidth(),
                            imagen.getHeight(), "adjunta: " + documento.getNombre()));
                }
            }
        }
        return candidatas;
    }

    private List<Candidata> delPdf(DocumentoEntrada pdf, boolean conPaginas) {
        String lote = UUID.randomUUID().toString();
        List<CandidataImagen> extraidas;
        try {
            extraidas = imagenesDePdf.extraer(lote, pdf.getContenido());
        } catch (RuntimeException ilegible) {
            return List.of();
        }
        return extraidas.stream()
                .filter(imagen -> conPaginas || INCRUSTADA.equals(imagen.origen()))
                .map(imagen -> new Candidata(DE_PDF + lote + ":" + imagen.clave(),
                        "/propuestas/candidata/" + lote + "/" + imagen.clave(), imagen.ancho(), imagen.alto(),
                        (INCRUSTADA.equals(imagen.origen()) ? "de " : imagen.origen() + " de ") + pdf.getNombre()))
                .toList();
    }

    /** Una imagen incrustada ya extraída, para pintarla en la pantalla. */
    public Optional<byte[]> incrustada(String lote, String clave) {
        try {
            return imagenesDePdf.candidata(lote, clave);
        } catch (RuntimeException noValida) {
            return Optional.empty();
        }
    }

    /** Una imagen adjunta como JPEG enderezado, para pintarla en la pantalla; vacío si ese documento no es una imagen legible. */
    public Optional<byte[]> adjuntaEnJpeg(Long documentoId) {
        return documentos.findById(documentoId)
                .filter(ProcesadorEntradas::esImagen)
                .flatMap(documento -> imagenes.jpegReducido(documento.getNombre(), documento.getContenido()));
    }

    /**
     * Las marcadas, ya como JPEG reducido, listas para guardarse.
     *
     * @throws IllegalArgumentException si una ya no está (las de un PDF caducan a
     *                                  la media hora) o no es de esta propuesta
     */
    public List<FotoElegida> elegidas(Long propuestaId, List<String> claves) {
        if (claves == null || claves.isEmpty()) {
            return List.of();
        }
        PropuestaIa propuesta = propuestas.findById(propuestaId)
                .orElseThrow(() -> new IllegalArgumentException("Esa propuesta ya no existe."));
        List<FotoElegida> elegidas = new ArrayList<>();
        for (String clave : claves) {
            if (clave != null && clave.startsWith(DE_DOCUMENTO)) {
                elegidas.add(adjunta(propuesta, clave.substring(DE_DOCUMENTO.length())));
            } else if (clave != null && clave.startsWith(DE_PDF)) {
                elegidas.add(delPdf(clave.substring(DE_PDF.length())));
            } else {
                throw new IllegalArgumentException("No se reconoce una de las imágenes marcadas: vuelve a abrir la "
                        + "propuesta.");
            }
        }
        return elegidas;
    }

    private FotoElegida adjunta(PropuestaIa propuesta, String id) {
        DocumentoEntrada documento;
        try {
            documento = documentos.findById(Long.valueOf(id)).orElse(null);
        } catch (NumberFormatException e) {
            documento = null;
        }
        if (documento == null || !documento.getEntradaId().equals(propuesta.getEntradaId())) {
            throw new IllegalArgumentException("Una de las imágenes marcadas ya no está: vuelve a abrir la "
                    + "propuesta.");
        }
        String nombre = documento.getNombre();
        byte[] jpeg = imagenes.jpegReducido(nombre, documento.getContenido()).orElseThrow(
                () -> new IllegalArgumentException("«" + nombre + "» no es una imagen que se pueda leer."));
        return new FotoElegida(conExtensionJpg(nombre), jpeg);
    }

    private FotoElegida delPdf(String loteYClave) {
        int corte = loteYClave.indexOf(':');
        Optional<byte[]> png = corte < 0 ? Optional.empty()
                : incrustada(loteYClave.substring(0, corte), loteYClave.substring(corte + 1));
        if (png.isEmpty()) {
            throw new IllegalArgumentException("Las imágenes han caducado: vuelve a abrir la propuesta.");
        }
        String clave = loteYClave.substring(corte + 1);
        BufferedImage imagen = leer(png.get());
        if (imagen == null) {
            throw new IllegalArgumentException("Una de las imágenes del PDF no se puede leer.");
        }
        try {
            return new FotoElegida(clave + ".jpg",
                    ReductorImagen.jpeg(ReductorImagen.reducir(imagen, ReductorImagen.LADO_MAXIMO)));
        } catch (IOException e) {
            throw new IllegalArgumentException("No se ha podido preparar una de las imágenes del PDF.");
        }
    }

    private static BufferedImage leer(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException | RuntimeException ilegible) {
            return null;
        }
    }

    private static String conExtensionJpg(String nombre) {
        int punto = nombre.lastIndexOf('.');
        return (punto > 0 ? nombre.substring(0, punto) : nombre) + ".jpg";
    }
}
