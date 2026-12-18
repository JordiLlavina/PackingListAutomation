package com.puntotres.packinglist.web;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

import com.puntotres.packinglist.service.expediciones.ConexionMagaprod;
import com.puntotres.packinglist.service.expediciones.TipoCaja;

import jakarta.annotation.PreDestroy;

/**
 * La conexión al programa de expediciones del ERP de quien usa la pantalla:
 * una por sesión del navegador, como si cada móvil abriera su propio
 * navegador con el programa viejo. Al caducar la sesión se sale del ERP.
 */
@Component
@SessionScope
public class ExpedicionEnCurso {

    private ConexionMagaprod conexion;
    /** Nombre ya ordenado de cada tipo de caja, para rotular la caja abierta. */
    private final Map<String, String> tipos = new HashMap<>();

    public ConexionMagaprod conexion() {
        return conexion;
    }

    public void empezar(ConexionMagaprod nueva) {
        terminar();
        this.conexion = nueva;
    }

    public void recordarTipos(List<TipoCaja> lista) {
        tipos.clear();
        for (TipoCaja t : lista) {
            tipos.put(t.id(), t.nombre());
        }
    }

    public String nombreTipo(String id) {
        return id == null ? null : tipos.getOrDefault(id, id);
    }

    @PreDestroy
    public void terminar() {
        if (conexion != null) {
            conexion.salir();
            conexion = null;
        }
        tipos.clear();
    }
}
