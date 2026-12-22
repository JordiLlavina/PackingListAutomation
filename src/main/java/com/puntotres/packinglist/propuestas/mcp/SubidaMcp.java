package com.puntotres.packinglist.propuestas.mcp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.Adjunto;
import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.modelos.QuienEs;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Donde una sesión de Claude sube la ficha técnica y las fotos de una
 * propuesta que acaba de hacer por el MCP:
 * {@code curl -F "fichero=@ficha.pdf" -F "fichero=@foto.jpg" <dirección>}.
 * La dirección la da {@code proponer_*} (o {@code subir_documentos}) y lleva
 * un código de {@link SubidasClaude}, que hace de llave: la ruta es de las
 * abiertas, como {@code /mcp}. Además se vuelve a mirar que el usuario siga
 * pudiendo (activo y de despacho) y {@link Propuestas#adjuntar} que la
 * propuesta siga pendiente y sea suya.
 *
 * Contesta siempre en JSON con un «mensaje» que la sesión pueda contar.
 */
@RestController
public class SubidaMcp {

    static final String RUTA = ServidorMcp.RUTA + "/subida";

    private final SubidasClaude subidas;
    private final Propuestas propuestas;
    private final QuienEs quienes;
    private final PropuestasProperties props;

    public SubidaMcp(SubidasClaude subidas, Propuestas propuestas, QuienEs quienes, PropuestasProperties props) {
        this.subidas = subidas;
        this.propuestas = propuestas;
        this.quienes = quienes;
        this.props = props;
    }

    @PostMapping(path = RUTA + "/{codigo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> subir(@PathVariable String codigo,
                                                     @RequestParam(name = "fichero", required = false)
                                                     List<MultipartFile> ficheros,
                                                     HttpServletRequest peticion) throws IOException {
        if (!props.getMcp().isActivo()) {
            return ResponseEntity.notFound().build();
        }
        if (!ServidorMcp.mismoOrigen(peticion)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Optional<SubidasClaude.Subida> subida = subidas.vigente(codigo)
                .filter(abierta -> quienes.siPuede(abierta.usuarioId()).isPresent());
        if (subida.isEmpty()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("mensaje", "Esta dirección de subida ya "
                    + "no vale (caduca a las " + SubidasClaude.HORAS + " horas o al reiniciar el programa): pide "
                    + "otra con la herramienta subir_documentos."));
        }
        List<Adjunto> adjuntos = new ArrayList<>();
        for (MultipartFile fichero : ficheros == null ? List.<MultipartFile>of() : ficheros) {
            if (fichero.isEmpty()) {
                continue;
            }
            if (fichero.getSize() > Propuestas.MAX_BYTES_ADJUNTO) {
                return ResponseEntity.badRequest().body(Map.of("mensaje", "«"
                        + Propuestas.soloNombre(fichero.getOriginalFilename()) + "» pesa más de "
                        + Propuestas.MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB."));
            }
            adjuntos.add(new Adjunto(fichero.getOriginalFilename(), fichero.getContentType(), fichero.getBytes()));
        }
        try {
            List<String> guardados = propuestas.adjuntar(subida.get().propuestaId(), subida.get().usuarioId(),
                    adjuntos);
            return ResponseEntity.ok(Map.of("propuesta", subida.get().propuestaId(), "subidos", guardados,
                    "mensaje", "Subidos a la propuesta " + subida.get().propuestaId() + ": "
                            + String.join(", ", guardados) + "."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
        }
    }
}
