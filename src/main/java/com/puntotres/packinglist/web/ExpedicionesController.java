package com.puntotres.packinglist.web;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.puntotres.packinglist.config.ExpedicionesProperties;
import com.puntotres.packinglist.service.expediciones.CatalogoArticulosErp;

/**
 * Las dos páginas de /expediciones: la pantalla de trabajo (todo lo demás va
 * por {@link ExpedicionesApiController}) y la de subir el excel de artículos
 * de ICSUITE para el autocompletado.
 */
@Controller
public class ExpedicionesController {

    private final CatalogoArticulosErp catalogo;
    private final ExpedicionesProperties propiedades;

    public ExpedicionesController(CatalogoArticulosErp catalogo, ExpedicionesProperties propiedades) {
        this.catalogo = catalogo;
        this.propiedades = propiedades;
    }

    @GetMapping("/expediciones")
    public String pantalla(Model model) {
        model.addAttribute("articulosCatalogo", catalogo.total());
        return "expediciones";
    }

    @GetMapping("/expediciones/articulos")
    public String articulos(Model model) {
        model.addAttribute("total", catalogo.total());
        model.addAttribute("aprendidos", catalogo.aprendidosDelErp());
        model.addAttribute("ultimaImportacion", catalogo.ultimaImportacion());
        model.addAttribute("erp", propiedades.getMagaprodUrl());
        return "expediciones-articulos";
    }

    @PostMapping("/expediciones/articulos")
    public String importar(@RequestParam("excel") MultipartFile excel, RedirectAttributes flash) {
        if (excel == null || excel.isEmpty()) {
            flash.addFlashAttribute("error", "No se ha subido ningún excel");
            return "redirect:/expediciones/articulos";
        }
        try (InputStream in = excel.getInputStream()) {
            flash.addFlashAttribute("resultado", catalogo.importar(in));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        } catch (IOException | RuntimeException e) {
            flash.addFlashAttribute("error", "No se ha podido leer el excel: "
                    + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
        return "redirect:/expediciones/articulos";
    }
}
