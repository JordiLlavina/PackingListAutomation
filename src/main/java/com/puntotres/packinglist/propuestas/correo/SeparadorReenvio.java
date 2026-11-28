package com.puntotres.packinglist.propuestas.correo;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Separa, en un correo reenviado, lo que <b>escribió quien reenvía</b> (encima)
 * de lo <b>reenviado</b> (debajo). Solo lo primero se trata como una
 * indicación suya y puede llevar la palabra clave que fija el tipo; lo demás
 * es material a leer.
 *
 * El fallo seguro manda: <b>lo que no se sabe que escribió la persona nunca se
 * trata como una indicación suya</b>. Si no se reconoce dónde empieza lo
 * reenviado, no hay instrucción, no se busca palabra clave y todo el cuerpo es
 * material ({@link Partes#fiable()} falso).
 *
 * Dos pistas, en este orden: la parte propia del mensaje que da el buzón
 * ({@code uniqueBody} de Microsoft Graph), cuando es de verdad un trozo del
 * cuerpo y no el cuerpo entero; y, si no, la primera cabecera de reenvío
 * reconocible. <b>Falta comprobarlo con reenvíos de verdad</b> desde Outlook
 * de escritorio y desde el móvil: hasta que exista el buzón, estas cabeceras
 * son las que se conocen, no las que se han visto llegar.
 */
public final class SeparadorReenvio {

    /**
     * Lo que se saca de un cuerpo.
     *
     * @param instruccion lo que escribió quien reenvía; vacío si no escribió nada o no se sabe
     * @param material    lo reenviado, o el cuerpo entero si no se ha podido separar
     * @param fiable      si se ha reconocido dónde empieza lo reenviado
     */
    public record Partes(String instruccion, String material, boolean fiable) {
    }

    /**
     * Dónde empieza lo reenviado: la raya de «Mensaje original» / «Forwarded
     * message», el «Inicio del mensaje reenviado» de Apple, o la cabecera
     * «De: … / Enviado: …» que pone Outlook (con «el», en inglés, en italiano).
     */
    private static final Pattern CABECERA = Pattern.compile(
            "(?im)^[ \\t>]*(?:"
                    + "-{2,}[ \\t]*(?:mensaje original|original message|forwarded message|mensaje reenviado"
                    + "|messaggio inoltrato|messaggio originale)[ \\t]*-{2,}"
                    + "|(?:inicio del mensaje reenviado|begin forwarded message)[ \\t]*:"
                    + "|_{8,}[ \\t]*$"
                    + "|(?:de|from|da)[ \\t]*:[^\\n]*\\n(?:[^\\n]*\\n){0,2}?[ \\t>]*(?:enviado(?: el)?|sent|fecha|date"
                    + "|inviato|data)[ \\t]*:"
                    + ")");

    /** Las firmas que pone solo el móvil: no las escribió nadie, así que no son una indicación. */
    private static final Pattern FIRMA_DEL_MOVIL = Pattern.compile(
            "(?im)^[ \\t]*(?:enviado desde mi .*|sent from my .*|obtener outlook para .*|get outlook for .*"
                    + "|enviado desde outlook.*|sent from outlook.*)$");

    private SeparadorReenvio() {
    }

    /**
     * @param cuerpo       el cuerpo entero del correo, en texto
     * @param cuerpoPropio la parte propia del mensaje según el buzón; null o vacío si no la da
     */
    public static Partes separar(String cuerpo, String cuerpoPropio) {
        String entero = cuerpo == null ? "" : cuerpo.strip();
        String propio = cuerpoPropio == null ? "" : cuerpoPropio.strip();
        boolean trozo = !propio.isEmpty() && propio.length() < entero.length() && entero.startsWith(propio);

        String dondeBuscar = trozo ? propio : entero;
        Matcher cabecera = CABECERA.matcher(dondeBuscar);
        if (cabecera.find()) {
            return new Partes(limpia(dondeBuscar.substring(0, cabecera.start())),
                    entero.substring(cabecera.start()).strip(), true);
        }
        if (trozo) {
            return new Partes(limpia(propio), entero.substring(propio.length()).strip(), true);
        }
        return new Partes("", entero, false);
    }

    private static String limpia(String escrito) {
        return FIRMA_DEL_MOVIL.matcher(escrito).replaceAll("").strip();
    }
}
