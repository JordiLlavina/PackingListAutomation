package com.puntotres.packinglist.propuestas.ia;

import java.util.List;

/** El reparto de los documentos de una entrada entre tipos; vacío si no es de ninguno. */
public record Clasificacion(List<Reparto> repartos, Uso uso) {
}
