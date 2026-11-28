package com.puntotres.packinglist.web;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.PruebaModelos;
import com.puntotres.packinglist.propuestas.PruebaModelos.ResultadoPrueba;
import com.puntotres.packinglist.propuestas.TiposPropuesta;
import com.puntotres.packinglist.propuestas.ia.AjustesIa;
import com.puntotres.packinglist.propuestas.ia.AjustesIa.CosteModelo;
import com.puntotres.packinglist.propuestas.ia.AjustesIa.FilaAjuste;
import com.puntotres.packinglist.propuestas.ia.InstruccionesIa;
import com.puntotres.packinglist.propuestas.ia.InstruccionesIa.Seccion;
import com.puntotres.packinglist.propuestas.ia.LectorIa;
import com.puntotres.packinglist.propuestas.ia.ModelosNuevos;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * Los ajustes de la IA de las propuestas ({@code /propuestas/ajustes}): qué
 * modelo hace cada lectura, lo que cuesta con cada uno y el texto que recibe.
 * Es para que quien paga la factura pueda medir y elegir, sin tocar código.
 *
 * Sin login, como la bandeja. El daño de que cualquiera de la red entre aquí
 * está acotado: el servidor solo acepta un modelo de la lista del yml y las
 * instrucciones se ven pero no se editan.
 */
@Controller
public class AjustesIaController {

    private static final String BASE = "/propuestas/ajustes";
    private static final Locale ES = Locale.forLanguageTag("es");

    /** Una lectura en la tabla: su modelo elegido y, debajo, los demás de la lista para comparar. */
    public record FilaVista(String clave, String nombre, String modelo, CosteVista elegido, List<CosteVista> otros) {
    }

    /** Lo que cuesta una lectura con un modelo, ya en texto. */
    public record CosteVista(String modeloId, String nombre, String coste, String lecturas, String tarda) {
    }

    private final AjustesIa ajustes;
    private final TiposPropuesta tipos;
    private final PropuestasProperties props;
    private final LectorIa lector;
    private final ModelosNuevos modelosNuevos;
    private final PruebaModelos prueba;

    public AjustesIaController(AjustesIa ajustes, TiposPropuesta tipos, PropuestasProperties props, LectorIa lector,
                               ModelosNuevos modelosNuevos, PruebaModelos prueba) {
        this.modelosNuevos = modelosNuevos;
        this.prueba = prueba;
        this.ajustes = ajustes;
        this.tipos = tipos;
        this.props = props;
        this.lector = lector;
    }

    @GetMapping(BASE)
    public String ajustes(Model model) {
        model.addAttribute("filas", ajustes.filas().stream().map(AjustesIaController::vista).toList());
        model.addAttribute("modelos", props.getModelos());
        model.addAttribute("iaDisponible", lector.disponible());
        model.addAttribute("modelosNuevos", modelosNuevos.porVer());
        model.addAttribute("modelosDesaparecidos", modelosNuevos.desaparecidos());
        model.addAttribute("entradasDePrueba", prueba.entradasRecientes());
        return "propuestas-ajustes";
    }

    /** Elige el modelo de una lectura. Vale para las lecturas siguientes; un modelo de fuera de la lista es un 400. */
    @PostMapping(BASE + "/modelo")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> modelo(@RequestParam String clave, @RequestParam String modelo) {
        try {
            ajustes.cambiar(clave, modelo);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "mensaje", e.getMessage()));
        }
    }

    /**
     * El texto que recibe el modelo en una lectura, para la ventana ⓘ. Sale de
     * los mismos métodos que montan la petición, no de una copia.
     */
    @GetMapping(BASE + "/instrucciones/{clave}")
    @ResponseBody
    public Map<String, Object> instrucciones(@PathVariable String clave) {
        if (AjustesIa.CLASIFICAR.equals(clave)) {
            return Map.of("titulo", "Lo que recibe la IA para clasificar",
                    "secciones", InstruccionesIa.paraEnsenar(null, tipos.todos()));
        }
        TipoPropuesta tipo = tipos.porClave(clave).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Seccion> secciones = InstruccionesIa.paraEnsenar(tipo, tipos.todos());
        return Map.of("titulo", "Lo que recibe la IA para leer «" + tipo.nombre() + "»", "secciones", secciones);
    }

    /** Da por visto el aviso de un modelo nuevo: deja de salir. */
    @PostMapping(BASE + "/modelo-visto")
    public String modeloVisto(@RequestParam String id) {
        modelosNuevos.visto(id);
        return "redirect:" + BASE;
    }

    // --- La prueba de modelos ---

    /** Lo que costaría la prueba, para decirlo antes de lanzarla: una prueba gasta API. */
    @PostMapping(BASE + "/prueba/estimar")
    @ResponseBody
    public Map<String, Object> estimarPrueba(@RequestParam String clave,
                                             @RequestParam(required = false) List<String> modelos) {
        Double estimado = prueba.estimado(clave, modelos);
        return Map.of("ok", true, "texto", estimado == null ? "" : "unos " + dolares(estimado) + " con un email de "
                + "referencia");
    }

    /** Lanza la prueba y contesta su identificador; el resultado se pide aparte mientras corre. */
    @PostMapping(BASE + "/prueba")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> lanzarPrueba(@RequestParam String clave, @RequestParam Long entrada,
                                                            @RequestParam(required = false) List<String> modelos) {
        try {
            return ResponseEntity.ok(Map.of("ok", true, "pruebaId", prueba.lanzar(clave, entrada, modelos)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "mensaje", e.getMessage()));
        }
    }

    @GetMapping(BASE + "/prueba/{pruebaId}")
    @ResponseBody
    public ResultadoPrueba resultadoPrueba(@PathVariable String pruebaId) {
        return prueba.resultado(pruebaId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // --- Ayudas ---

    private static FilaVista vista(FilaAjuste fila) {
        return new FilaVista(fila.clave(), fila.nombre(), fila.modelo(),
                fila.elegido() == null ? null : vista(fila.elegido()), fila.otros().stream()
                        .map(AjustesIaController::vista).toList());
    }

    private static CosteVista vista(CosteModelo coste) {
        String texto;
        if (coste.medido() != null) {
            texto = dolares(coste.medido()) + " de media"
                    + (coste.estimado() == null ? "" : " · estimado ≈ " + dolares(coste.estimado()));
        } else {
            texto = coste.estimado() == null ? "sin estimación" : "≈ " + dolares(coste.estimado()) + " estimado";
        }
        return new CosteVista(coste.modeloId(), coste.nombre(), texto,
                coste.lecturas() == 0 ? "—" : String.valueOf(coste.lecturas()),
                coste.segundosMedios() == null ? "—" : String.format(ES, "%.0f s", coste.segundosMedios()));
    }

    /** Un importe con los decimales que hacen falta para que no se quede en «0,00 $». */
    static String dolares(double importe) {
        String formato = importe >= 0.1 ? "%.2f $" : importe >= 0.01 ? "%.3f $" : "%.4f $";
        return String.format(ES, formato, importe);
    }
}
