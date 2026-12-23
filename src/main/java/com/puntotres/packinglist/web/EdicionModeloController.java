package com.puntotres.packinglist.web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import com.puntotres.packinglist.modelos.api.DescargaFichero;
import com.puntotres.packinglist.modelos.service.Documentos;
import com.puntotres.packinglist.modelos.persistence.DocumentoModelo;
import com.puntotres.packinglist.service.cargamodelos.CargadorModelos;
import com.puntotres.packinglist.service.cargamodelos.CargadorModelos.CargaFallida;
import com.puntotres.packinglist.service.cargamodelos.ConstructorLote;
import com.puntotres.packinglist.service.cargamodelos.ConstructorLote.Candidatas;
import com.puntotres.packinglist.service.cargamodelos.EdicionModelo;
import com.puntotres.packinglist.service.cargamodelos.LoteCarga;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga.Progreso;
import com.puntotres.packinglist.service.cargamodelos.VistasCarga.VistaLote;
import com.puntotres.packinglist.service.corte.ConversorFotos;
import com.puntotres.packinglist.web.EdicionesModeloEnCurso.Edicion;
import com.puntotres.packinglist.web.PanelLote.EleccionFicha;
import com.puntotres.packinglist.web.PanelLote.RespuestaModelo;

/**
 * «Editar» un modelo del catálogo entero: el panel de la carga en batería con
 * ese modelo solo, pintado por el mismo {@code carga-modelos.js} en modo
 * edición. Las rutas de la página cuelgan de
 * {@code /catalogo/modelos/{modeloId}/edicion} con la misma forma que las de
 * la batería, para que el script solo cambie la base.
 *
 * El lote vive en la sesión ({@link EdicionesModeloEnCurso}, uno por modelo)
 * hasta «Guardar cambios» o «Cancelar», así que recargar la página no pierde
 * nada. Guardar y cancelar son envíos normales que vuelven al catálogo con el
 * cliente y la temporada de donde se abrió.
 */
@Controller
public class EdicionModeloController {

    private static final Logger LOG = LoggerFactory.getLogger(EdicionModeloController.class);
    private static final String SIN_EDICION = "Esta edición ya no está: se ha guardado, se ha cancelado, la sesión "
            + "ha caducado o se ha vuelto a abrir el modelo en otra pestaña. Vuelve a abrirlo desde el catálogo.";

    /** No hay edición de ese modelo en la sesión: la pantalla lo dice y manda al catálogo. */
    static class SinEdicion extends RuntimeException {
    }

    private final EdicionesModeloEnCurso enCurso;
    private final ConstructorLote constructor;
    private final CargadorModelos cargador;
    private final PanelLote panel;
    private final Documentos documentos;

    public EdicionModeloController(EdicionesModeloEnCurso enCurso, ConstructorLote constructor,
                                   CargadorModelos cargador, PanelLote panel, Documentos documentos) {
        this.enCurso = enCurso;
        this.constructor = constructor;
        this.cargador = cargador;
        this.panel = panel;
        this.documentos = documentos;
    }

    // --- Abrir, la página, guardar y cancelar ---

    /** El lápiz del catálogo: empieza (o vuelve a empezar) la edición de ese modelo y abre su página. */
    @GetMapping("/catalogo/modelos/{modeloId}/editar")
    public String abrir(@PathVariable Long modeloId, @RequestParam(required = false) Long temporada,
                        @RequestParam(defaultValue = "false") boolean inactivas,
                        RedirectAttributes redirect) {
        Path directorio = null;
        try {
            directorio = Files.createTempDirectory(ConversorFotos.PREFIJO_DIRECTORIO);
            LoteCarga lote = constructor.paraEditar(modeloId, directorio);
            enCurso.empezar(modeloId, lote, temporada, inactivas);
            return "redirect:/catalogo/modelos/" + modeloId + "/edicion";
        } catch (IllegalArgumentException e) {
            CorteEnCurso.borrar(directorio);
            redirect.addFlashAttribute("mensajeError", e.getMessage() + ".");
            return "redirect:/catalogo";
        } catch (IOException e) {
            CorteEnCurso.borrar(directorio);
            LOG.error("No se ha podido preparar la edición del modelo {}", modeloId, e);
            redirect.addFlashAttribute("mensajeError", "No se ha podido abrir el modelo: vuelve a intentarlo.");
            return "redirect:/catalogo";
        }
    }

    /** La página de la edición; sin edición en la sesión (caducada, o un marcador), se vuelve a abrir. */
    @GetMapping("/catalogo/modelos/{modeloId}/edicion")
    public String pagina(@PathVariable Long modeloId, Model model) {
        Edicion edicion = enCurso.de(modeloId).orElse(null);
        if (edicion == null) {
            return "redirect:/catalogo/modelos/" + modeloId + "/editar";
        }
        LoteCarga lote = edicion.lote();
        String visible;
        synchronized (lote) {
            visible = lote.modelos().isEmpty() ? "" : lote.modelos().get(0).nombreVisible();
        }
        model.addAttribute("modeloId", modeloId);
        model.addAttribute("titulo", "Editar el modelo " + visible);
        model.addAttribute("volver", volver(lote.cliente(), edicion.temporadaCatalogo(), edicion.inactivasCatalogo()));
        return "catalogo-editar-modelo";
    }

    /** «Guardar cambios»: todo o nada; con algo que falte o que falle, se vuelve a la página con el error. */
    @PostMapping("/catalogo/modelos/{modeloId}/edicion/guardar")
    public String guardar(@PathVariable Long modeloId, RedirectAttributes redirect) {
        Edicion edicion = enCurso.de(modeloId).orElse(null);
        if (edicion == null) {
            redirect.addFlashAttribute("mensajeError", SIN_EDICION);
            return "redirect:/catalogo";
        }
        LoteCarga lote = edicion.lote();
        String visible;
        synchronized (lote) {
            visible = lote.modelos().isEmpty() ? "" : lote.modelos().get(0).nombreVisible();
            try {
                cargador.guardarEdicion(lote);
            } catch (IllegalArgumentException | CargaFallida e) {
                redirect.addFlashAttribute("mensajeError", e.getMessage());
                return "redirect:/catalogo/modelos/" + modeloId + "/edicion";
            }
        }
        enCurso.terminar(modeloId);
        redirect.addFlashAttribute("mensaje", "Guardado el modelo " + visible + ".");
        return "redirect:" + volver(lote.cliente(), edicion.temporadaCatalogo(), edicion.inactivasCatalogo());
    }

    /** «Cancelar»: no se guarda nada y se vuelve al catálogo. */
    @PostMapping("/catalogo/modelos/{modeloId}/edicion/descartar")
    public String descartar(@PathVariable Long modeloId) {
        Edicion edicion = enCurso.de(modeloId).orElse(null);
        enCurso.terminar(modeloId);
        return "redirect:" + (edicion == null ? "/catalogo" : volver(edicion.lote().cliente(),
                edicion.temporadaCatalogo(), edicion.inactivasCatalogo()));
    }

    /** Un documento que el modelo ya tiene, para abrirlo desde la edición. Solo los de ese modelo. */
    @GetMapping("/catalogo/modelos/{modeloId}/edicion/documentos/{documentoId}")
    public ResponseEntity<Resource> documento(@PathVariable Long modeloId, @PathVariable Long documentoId) {
        DocumentoModelo documento = documentos.conBytes(documentoId)
                .filter(encontrado -> modeloId.equals(encontrado.getModeloId()))
                .orElse(null);
        if (documento == null) {
            return ResponseEntity.notFound().build();
        }
        return DescargaFichero.servir(documento.getNombre(), documento.getMime(), documento.getBytes());
    }

    // --- Lo que pide el panel (las mismas rutas que la batería, bajo la base de la edición) ---

    @GetMapping("/catalogo/modelos/{modeloId}/edicion/estado")
    @ResponseBody
    public VistaLote estado(@PathVariable Long modeloId) {
        return panel.estado(lote(modeloId));
    }

    @GetMapping("/catalogo/modelos/{modeloId}/edicion/progreso")
    @ResponseBody
    public Progreso progreso(@PathVariable Long modeloId) {
        return panel.progreso(lote(modeloId));
    }

    /** Mantiene viva la sesión mientras se edita. */
    @PostMapping("/catalogo/modelos/{modeloId}/edicion/latido")
    @ResponseBody
    public ResponseEntity<Void> latido(@PathVariable Long modeloId) {
        lote(modeloId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}")
    @ResponseBody
    public RespuestaModelo editar(@PathVariable Long modeloId, @PathVariable int id,
                                  @RequestBody EdicionModelo edicion) {
        return panel.editar(lote(modeloId), id, edicion);
    }

    @PostMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}/ficheros")
    @ResponseBody
    public RespuestaModelo subir(@PathVariable Long modeloId, @PathVariable int id,
                                 @RequestParam List<MultipartFile> ficheros) throws IOException {
        return panel.subir(lote(modeloId), id, ficheros);
    }

    @GetMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}/fotos/{fotoId}")
    public ResponseEntity<byte[]> foto(@PathVariable Long modeloId, @PathVariable int id,
                                       @PathVariable String fotoId) throws IOException {
        return panel.foto(lote(modeloId), id, fotoId);
    }

    @GetMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}/fichas/{fichaId}")
    public ResponseEntity<byte[]> ficha(@PathVariable Long modeloId, @PathVariable int id,
                                        @PathVariable String fichaId) throws IOException {
        return panel.ficha(lote(modeloId), id, fichaId);
    }

    @GetMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}/fichas/{fichaId}/candidatas")
    @ResponseBody
    public Candidatas candidatas(@PathVariable Long modeloId, @PathVariable int id,
                                 @PathVariable String fichaId) throws IOException {
        return panel.candidatas(lote(modeloId), id, fichaId);
    }

    @GetMapping("/catalogo/modelos/{modeloId}/edicion/candidatas/{loteId}/{clave}")
    public ResponseEntity<byte[]> candidata(@PathVariable Long modeloId, @PathVariable String loteId,
                                            @PathVariable String clave) {
        lote(modeloId);
        return panel.candidata(loteId, clave);
    }

    @PostMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}/fichas/{fichaId}/elegir")
    @ResponseBody
    public RespuestaModelo elegir(@PathVariable Long modeloId, @PathVariable int id, @PathVariable String fichaId,
                                  @RequestBody EleccionFicha eleccion) throws IOException {
        return panel.elegir(lote(modeloId), id, fichaId, eleccion);
    }

    @DeleteMapping("/catalogo/modelos/{modeloId}/edicion/modelos/{id}/fichas/{fichaId}")
    @ResponseBody
    public RespuestaModelo quitarFicha(@PathVariable Long modeloId, @PathVariable int id,
                                       @PathVariable String fichaId) {
        return panel.quitarFicha(lote(modeloId), id, fichaId);
    }

    private LoteCarga lote(Long modeloId) {
        return enCurso.de(modeloId).map(Edicion::lote).orElseThrow(SinEdicion::new);
    }

    /**
     * El catálogo con el cliente del modelo, la temporada con la que estaba
     * filtrado y «Mostrar temporadas inactivas» si estaba marcado.
     */
    private static String volver(String cliente, Long temporada, boolean inactivas) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromPath("/catalogo")
                .queryParam("cliente", cliente == null ? "" : cliente.trim().toUpperCase(Locale.ROOT));
        if (temporada != null) {
            uri.queryParam("temporada", temporada);
        }
        if (inactivas) {
            uri.queryParam("inactivas", true);
        }
        return uri.build().toUriString();
    }

    // --- Errores de las peticiones del panel: siempre un JSON con su mensaje ---

    @ExceptionHandler(SinEdicion.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> sinEdicion() {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of("mensaje", SIN_EDICION));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> peticionMala(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("mensaje",
                e.getMessage() != null ? e.getMessage() : "No se ha podido hacer"));
    }

    @ExceptionHandler(IOException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> discoMalo(IOException e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("mensaje",
                "No se ha podido leer o guardar un fichero: vuelve a intentarlo"));
    }
}
