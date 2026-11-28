package com.puntotres.packinglist.propuestas.persistence;

/** Dónde está una entrada en su lectura: sin empezar, en ello, leída (con sus propuestas) o fallida tras agotar los intentos. */
public enum EstadoEntrada {
    PENDIENTE, LEYENDO, LEIDA, ERROR
}
