package com.puntotres.packinglist.propuestas.correo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.propuestas.correo.SeparadorReenvio.Partes;

/**
 * Qué parte de un correo reenviado escribió quien reenvía. Los cuerpos de
 * estos tests están escritos a mano con la forma que se conoce de cada
 * programa de correo: <b>no son reenvíos de verdad</b>, que no se han podido
 * ver porque el buzón todavía no existe.
 */
class SeparadorReenvioTest {

    @Test
    void unReenvioDeOutlookEnEspanolSeCortaEnSuCabecera() {
        Partes partes = SeparadorReenvio.separar("""
                Piel
                para AMI, temporada SS27

                ________________________________
                De: Luca Rossi <luca@conceria.test>
                Enviado: viernes, 27 de noviembre de 2026 10:31
                Para: Marta <marta@puntotres.test>
                Asunto: scheda tecnica

                Buongiorno, in allegato la scheda tecnica.
                """, null);

        assertTrue(partes.fiable());
        assertEquals("Piel\npara AMI, temporada SS27", partes.instruccion());
        assertTrue(partes.material().contains("Buongiorno, in allegato la scheda tecnica."), partes.material());
        assertFalse(partes.material().contains("para AMI"), "lo escrito encima no es material");
    }

    @Test
    void laCabeceraSeReconoceTambienConElEnInglesYSinRaya() {
        Partes conEl = SeparadorReenvio.separar("""
                mira esta
                De: Luca Rossi <luca@conceria.test>
                Enviado el: viernes, 27 de noviembre de 2026 10:31
                Asunto: scheda
                texto reenviado""", "");
        assertTrue(conEl.fiable());
        assertEquals("mira esta", conEl.instruccion());

        Partes ingles = SeparadorReenvio.separar("""
                for APC

                From: Luca Rossi <luca@conceria.test>
                Sent: Friday, November 27, 2026 10:31 AM
                Subject: technical sheet
                forwarded text""", null);
        assertTrue(ingles.fiable());
        assertEquals("for APC", ingles.instruccion());
        assertTrue(ingles.material().startsWith("From: Luca Rossi"), ingles.material());
    }

    @Test
    void elMensajeReenviadoDeGmailYElDelMovilSeReconocen() {
        Partes gmail = SeparadorReenvio.separar("""
                Ficha de piel

                ---------- Forwarded message ---------
                De: Luca <luca@conceria.test>
                Date: vie, 27 nov 2026 a las 10:31
                Subject: scheda
                cuerpo""", null);
        assertTrue(gmail.fiable());
        assertEquals("Ficha de piel", gmail.instruccion());

        Partes movil = SeparadorReenvio.separar("""
                Piel

                Obtener Outlook para iOS
                ________________________________
                De: Luca <luca@conceria.test>
                Enviado: Friday, November 27, 2026 10:31:00 AM
                cuerpo""", null);
        assertTrue(movil.fiable());
        assertEquals("Piel", movil.instruccion(), "la firma que pone el móvil no la escribió nadie");
    }

    @Test
    void sinNadaEscritoEncimaLaInstruccionEstaVacia() {
        Partes partes = SeparadorReenvio.separar("""

                -----Mensaje original-----
                De: Luca <luca@conceria.test>
                Enviado el: viernes
                cuerpo""", null);

        assertTrue(partes.fiable(), "se sabe dónde empieza lo reenviado: simplemente no escribió nada");
        assertEquals("", partes.instruccion());
    }

    @Test
    void sinCabeceraReconocibleNoHayInstruccionYTodoEsMaterial() {
        String cuerpo = "Piel\nBuongiorno, in allegato la scheda tecnica.\nSaluti, Luca";

        Partes partes = SeparadorReenvio.separar(cuerpo, null);

        assertFalse(partes.fiable(), "lo que no se sabe que escribió la persona no se trata como indicación suya");
        assertEquals("", partes.instruccion());
        assertEquals(cuerpo, partes.material());
    }

    @Test
    void laParteProPiaQueDaElBuzonMandaCuandoEsUnTrozoDelCuerpo() {
        String cuerpo = "Piel\npara AMI\n\nBuongiorno, in allegato la scheda tecnica.";

        Partes conTrozo = SeparadorReenvio.separar(cuerpo, "Piel\npara AMI");
        assertTrue(conTrozo.fiable());
        assertEquals("Piel\npara AMI", conTrozo.instruccion());
        assertEquals("Buongiorno, in allegato la scheda tecnica.", conTrozo.material());

        Partes cuerpoEntero = SeparadorReenvio.separar(cuerpo, cuerpo);
        assertFalse(cuerpoEntero.fiable(), "si el buzón da el cuerpo entero como parte propia, no ha separado nada");

        Partes vacio = SeparadorReenvio.separar(null, null);
        assertFalse(vacio.fiable());
        assertEquals("", vacio.material());
    }
}
