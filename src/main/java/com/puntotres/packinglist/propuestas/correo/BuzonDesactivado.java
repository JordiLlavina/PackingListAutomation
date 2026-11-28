package com.puntotres.packinglist.propuestas.correo;

import java.util.List;

/**
 * El buzón cuando no hay buzón: faltan sus variables ({@code BUZON_*}) o el
 * canal está apagado. No es un fallo: la entrada por correo arranca apagada,
 * la pantalla lo dice y todo lo demás funciona.
 */
public class BuzonDesactivado implements Buzon {

    @Override
    public boolean disponible() {
        return false;
    }

    @Override
    public List<CorreoRecibido> pendientes() {
        return List.of();
    }

    @Override
    public AdjuntosCorreo adjuntos(String id) {
        return AdjuntosCorreo.NINGUNO;
    }

    @Override
    public void mover(String id, Carpeta carpeta) {
        // No hay buzón del que mover nada.
    }

    @Override
    public void enviar(String para, String asunto, String texto) {
        // No hay buzón desde el que enviar nada.
    }
}
