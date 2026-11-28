package com.puntotres.packinglist.propuestas.ia;

import java.util.List;

/** Lo que el clasificador reparte a un tipo: su clave y los números (desde 1) de los documentos que le tocan. */
public record Reparto(String tipo, List<Integer> documentos) {
}
