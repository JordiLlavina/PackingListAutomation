package com.puntotres.packinglist.web;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import com.puntotres.packinglist.persistence.Talleres;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos;

@SpringBootTest
@AutoConfigureMockMvc
class TalleresControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Talleres talleres;

    @Autowired
    private CatalogoModelos catalogo;

    private Long idDe(String nombre) {
        return talleres.todos().stream().filter(t -> t.nombre().equals(nombre)).findFirst().orElseThrow().id();
    }

    @Test
    void vienenLosCuatroDelUsuarioYHayBotonEnElMenuDebajoDeClientes() throws Exception {
        assertTrue(talleres.nombresActivos().containsAll(
                List.of("Sweet Bag", "C&C Leather", "Antonio Muñiz P&G", "Adrián")));
        mvc.perform(get("/talleres")).andExpect(content().string(containsString("Antonio Muñiz P&amp;G")));
        String menu = mvc.perform(get("/menu")).andReturn().getResponse().getContentAsString();
        assertTrue(menu.indexOf("href=\"/clientes\"") < menu.indexOf("href=\"/talleres\""));
    }

    @Test
    void altaInactivarYBorrar() throws Exception {
        mvc.perform(post("/talleres").param("nombre", "  Taller Efímero ")).andExpect(redirectedUrl("/talleres"));
        assertTrue(talleres.nombresActivos().contains("Taller Efímero"));
        mvc.perform(post("/talleres").param("nombre", "TALLER EFÍMERO"))
                .andExpect(flash().attribute("mensajeError", containsString("Ya hay un taller")));

        String id = String.valueOf(idDe("Taller Efímero"));
        mvc.perform(post("/talleres/activo").param("id", id).param("activo", "false"));
        assertFalse(talleres.nombresActivos().contains("Taller Efímero"));
        assertEquals("Taller Efímero", talleres.todos().get(talleres.todos().size() - 1).nombre(), "al final");
        mvc.perform(post("/talleres/activo").param("id", id).param("activo", "true"));
        assertTrue(talleres.nombresActivos().contains("Taller Efímero"));

        mvc.perform(post("/talleres/borrar").param("id", id));
        assertTrue(talleres.todos().stream().noneMatch(t -> t.nombre().equals("Taller Efímero")));
    }

    @Test
    void unTallerConModelosNoSeBorra() throws Exception {
        talleres.alta("Taller Con Modelo");
        catalogo.asegurarArticulo("AMI", "TLL001.AL0001");
        assertTrue(talleres.enlazar("AMI", "TLL001", "taller con modelo"));
        mvc.perform(post("/talleres/borrar").param("id", String.valueOf(idDe("Taller Con Modelo"))))
                .andExpect(flash().attribute("mensajeError", containsString("1 modelo enlazado")));
        assertEquals("Taller Con Modelo", talleres.nombreDelModelo("AMI", "TLL001"));
    }
}
