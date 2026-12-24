package com.puntotres.packinglist.web;

import java.util.function.Supplier;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.puntotres.packinglist.persistence.Talleres;

/** Pantalla de talleres: alta, inactivación y borrado. Un taller no tiene más que el nombre. */
@Controller
public class TalleresController {

    private final Talleres talleres;

    public TalleresController(Talleres talleres) {
        this.talleres = talleres;
    }

    @GetMapping("/talleres")
    public String talleres(Model model) {
        model.addAttribute("talleres", talleres.todos());
        return "talleres";
    }

    @PostMapping("/talleres")
    public String alta(@RequestParam(required = false) String nombre, RedirectAttributes redirect) {
        redirect.addFlashAttribute("nombre", nombre);
        if (hacer(redirect, () -> "Añadido el taller " + talleres.alta(nombre).getNombre() + ".")) {
            redirect.addFlashAttribute("nombre", null);
        }
        return "redirect:/talleres";
    }

    @PostMapping("/talleres/activo")
    public String activo(@RequestParam Long id, @RequestParam boolean activo, RedirectAttributes redirect) {
        hacer(redirect, () -> talleres.cambiarActivo(id, activo).getNombre()
                + (activo ? " vuelve a estar activo: sale otra vez en los desplegables."
                        : " está inactivo: ya no sale en los desplegables."));
        return "redirect:/talleres";
    }

    @PostMapping("/talleres/borrar")
    public String borrar(@RequestParam Long id, RedirectAttributes redirect) {
        hacer(redirect, () -> "Borrado el taller " + talleres.borrar(id).getNombre() + ".");
        return "redirect:/talleres";
    }

    /** Hace el cambio y deja su mensaje, o el motivo por el que no se ha podido. */
    private static boolean hacer(RedirectAttributes redirect, Supplier<String> cambio) {
        try {
            redirect.addFlashAttribute("mensaje", cambio.get());
            return true;
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("mensajeError", e.getMessage());
            return false;
        }
    }
}
