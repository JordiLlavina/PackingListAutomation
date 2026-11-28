package com.puntotres.packinglist.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.puntotres.packinglist.propuestas.Propuestas;

/**
 * Portada de la aplicación: elige entre las dos familias de salidas
 * (packing list + etiquetas de caja + volcado ERP, o etiquetas de artículo).
 *
 * La raíz redirige al menú en vez de servirlo para que la portada tenga una
 * URL propia y no se rompa ningún enlace o marcador a "/".
 */
@Controller
public class MenuController {

    private final Propuestas propuestas;

    public MenuController(Propuestas propuestas) {
        this.propuestas = propuestas;
    }

    @GetMapping("/")
    public String raiz() {
        return "redirect:/menu";
    }

    /** La portada, con cuántas propuestas de la IA esperan a una persona: es lo que evita el montón olvidado. */
    @GetMapping("/menu")
    public String menu(Model model) {
        model.addAttribute("propuestasPendientes", propuestas.pendientes());
        return "menu";
    }

    /**
     * Menú de la sección de etiquetas de artículo: producción (el flujo de
     * EtiquetasArticuloController), SMS (EtiquetasSmsController) y, todavía
     * sin hacer, prototipos.
     * Vive aquí y no en EtiquetasArticuloController porque es una portada, no
     * un paso de ese flujo.
     */
    @GetMapping("/etiquetas-articulo")
    public String etiquetasArticulo() {
        return "etiquetas-articulo";
    }

    /**
     * Menú de los documentos del corte: producción (DocumentosCorteController,
     * en /documentos-corte/produccion) y SMS (CorteSmsController). Solo los
     * títulos, sin texto: lo que pide cada uno lo dice su pantalla.
     */
    @GetMapping("/documentos-corte")
    public String documentosCorte() {
        return "documentos-corte-menu";
    }
}
