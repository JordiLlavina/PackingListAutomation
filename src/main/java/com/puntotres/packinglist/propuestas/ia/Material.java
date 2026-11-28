package com.puntotres.packinglist.propuestas.ia;

import java.util.List;

/**
 * Lo que se le da a leer al modelo: el texto que llegó (el cuerpo del correo),
 * la indicación de quien lo mandó —aparte, porque es lo único que se trata
 * como una indicación y no como material— y los documentos.
 */
public record Material(String texto, String instruccion, List<DocumentoParaIa> documentos) {
}
