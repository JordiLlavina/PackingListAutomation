package com.puntotres.packinglist.propuestas.modelos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.ComoUsuario;
import com.puntotres.packinglist.modelos.persistence.Direccion;
import com.puntotres.packinglist.modelos.persistence.Modificacion;
import com.puntotres.packinglist.modelos.persistence.ModificacionRepository;
import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.modelos.service.ColaTaller;
import com.puntotres.packinglist.modelos.service.Modificaciones;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.persistence.Etapa;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.persistence.TipoArticulo;
import com.puntotres.packinglist.propuestas.DoblesPropuestas;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.Directo;
import com.puntotres.packinglist.propuestas.tipo.Extra;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

/**
 * La orden a Bachir: cómo Java decide de qué modelo se habla, qué hace
 * aceptar la propuesta en {@code /app} y, sobre todo, cuándo se atreve el
 * envío directo —la única escritura del centro de propuestas que no espera a
 * que nadie acepte—. Los modelos de este test empiezan por {@code PO1}.
 */
@SpringBootTest
class TipoOrdenTallerTest {

    @Autowired
    private TipoOrdenTaller tipo;

    @Autowired
    private ModeloRepository modelos;

    @Autowired
    private ModificacionRepository ordenes;

    @Autowired
    private Modificaciones modificaciones;

    @Autowired
    private ColaTaller cola;

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private ObjectMapper mapper;

    // --- De qué modelo se habla ---

    @Test
    void elModeloSoloCasaPorSuReferenciaExacta() {
        Long uno = modelo("AMI", "PO1-UNO");

        Casado casado = tipo.casar(elemento("", "po1-uno", "", "Cambiar la cremallera por una dorada.\nGracias",
                "FORNITURAS", "INVENTADA"), contexto(null));
        Casado parecido = tipo.casar(elemento("", "PO1-UN", "Asa", "Más larga"), contexto(null));
        Casado sinModelo = tipo.casar(elemento("", "", "Asa", "Más larga"), contexto(null));

        assertEquals(uno, casado.datos().path("modeloId").asLong());
        assertEquals("Cambiar la cremallera por una dorada.", casado.datos().path("titulo").asText(),
                "sin título, vale la primera línea del texto");
        assertEquals("[\"FORNITURAS\"]", casado.datos().path("razones").toString(),
                "una razón que no está en la lista no entra");
        assertTrue(revisables(casado).isEmpty(), casado.avisos().toString());

        assertTrue(parecido.datos().path("modeloId").isNull(), "PO1-UN no es PO1-UNO: no se elige el parecido");
        assertTrue(revisables(parecido).contains("modelo") && revisables(sinModelo).contains("modelo"));
    }

    @Test
    void laMismaReferenciaEnDosClientesSeEligeAManoSalvoQueSeDigaElCliente() {
        modelo("AMI", "PO1-DOS");
        Long deApc = modelo("APC", "PO1-DOS");

        Casado sinCliente = tipo.casar(elemento("", "PO1-DOS", "Asa", "Más larga"), contexto(null));
        Casado conCliente = tipo.casar(elemento("apc", "PO1-DOS", "Asa", "Más larga"), contexto(null));

        assertTrue(sinCliente.datos().path("modeloId").isNull());
        assertTrue(sinCliente.avisos().stream().anyMatch(aviso -> aviso.texto().contains("Hay 2 modelos")),
                sinCliente.avisos().toString());
        assertEquals(2, ((List<?>) tipo.modeloDeRevision(sinCliente.datos()).get("candidatos")).size(),
                "y la pantalla ofrece los dos");
        assertEquals(deApc, conCliente.datos().path("modeloId").asLong());
    }

    // --- Aceptar la propuesta ---

    @Test
    void aceptarCreaLaOrdenConSuNotaDeVozEnElPuestoElegidoYANombreDeQuienAcepta() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long modeloId = modelo("AMI", "PO1-ACEPTAR");
        Modificacion yaEnCola = modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId, null,
                "PO1 la que ya estaba", "", List.of()), actual(marta));
        ObjectNode datos = tipo.casar(elemento("", "PO1-ACEPTAR", "Asa más larga", "Dos centímetros más.",
                "MEDIDAS_PATRONES"), contexto(null)).datos();
        datos.put("antesDe", yaEnCola.getId());

        String resultado = tipo.aceptar(datos, List.of(pdf("croquis.pdf")), List.of(), new ContextoAceptar(
                QuienEs.de(marta), List.of(new Extra("nota.webm", "audio/webm", new byte[] {1, 2, 3}, 12))));

        Long id = Long.valueOf(resultado.substring("modificacion:".length()));
        assertEquals("/app/modificaciones/" + id, tipo.enlace(resultado));
        Modificacion orden = ordenes.findById(id).orElseThrow();
        assertEquals(Direccion.DESPACHO_A_TALLER, orden.getDireccion());
        assertEquals("Asa más larga", orden.getTitulo());
        assertEquals(marta.getId(), orden.getCreadaPor());
        assertTrue(orden.getPosicionCola() < ordenes.findById(yaEnCola.getId()).orElseThrow().getPosicionCola(),
                "delante de la que se eligió");
        String detalle = mapper.valueToTree(modificaciones.detalle(id)).toString();
        assertTrue(detalle.contains("nota.webm") && detalle.contains("croquis.pdf") && detalle.contains(
                "Dos centímetros más."), detalle);
    }

    @Test
    void sinModeloOSinUsuarioDeDespachoNoSeAcepta() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        Usuario taller = ComoUsuario.usuarioDePrueba(usuarios, Rol.TALLER);
        ObjectNode sinModelo = tipo.casar(elemento("", "", "Asa", "Más larga"), contexto(null)).datos();
        modelo("AMI", "PO1-PERMISO");
        ObjectNode bien = tipo.casar(elemento("", "PO1-PERMISO", "Asa", "Más larga"), contexto(null)).datos();

        assertThrows(IllegalArgumentException.class, () -> tipo.aceptar(sinModelo, List.of(), List.of(),
                ContextoAceptar.de(QuienEs.de(marta))));
        assertThrows(IllegalArgumentException.class, () -> tipo.aceptar(bien, List.of(), List.of()),
                "desde la pantalla del menú, que no sabe quién es");
        assertThrows(IllegalArgumentException.class, () -> tipo.aceptar(bien, List.of(), List.of(),
                ContextoAceptar.de(QuienEs.de(taller))), "el taller no se manda órdenes a sí mismo");
        assertEquals(0, ordenesDe("PO1-PERMISO"));
    }

    // --- El envío directo ---

    @Test
    void laDirectaEntraAlFinalDeLaColaSinUrgenciaYConElTextoLiteral() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long modeloId = modelo("AMI", "PO1-DIR");
        modificaciones.crearOrdenParaTaller(new Modificaciones.OrdenDespacho(modeloId, null, "PO1 otra de antes", "",
                List.of()), actual(marta));
        String texto = "Cambiar la cremallera del po1-dir. por una dorada\nY el tirador también, por favor.";

        Directo directo = tipo.directo(contexto(texto), List.of(pdf("foto del herraje.pdf")), QuienEs.de(marta));

        assertTrue(directo.enviado(), directo.motivo());
        Modificacion orden = ordenes.findById(Long.valueOf(directo.resultado().substring("modificacion:".length())))
                .orElseThrow();
        assertEquals(modeloId, orden.getModeloId());
        assertEquals("Cambiar la cremallera del po1-dir. por una dorada", orden.getTitulo(),
                "el título es la primera línea, tal cual");
        assertFalse(orden.isUrgente(), "una orden mandada sin mirar nunca es urgente");
        List<Modificacion> enCola = cola.cola();
        assertEquals(orden.getId(), enCola.get(enCola.size() - 1).getId(), "y entra la última de la cola");
        assertEquals(marta.getId(), orden.getCreadaPor());
        String detalle = mapper.valueToTree(modificaciones.detalle(orden.getId())).toString();
        assertTrue(detalle.contains("Y el tirador también, por favor.") && detalle.contains("foto del herraje.pdf"),
                "el texto entero, literal, y lo que venía adjunto: " + detalle);
        assertEquals(modeloId, directo.datos().path("modeloId").asLong(), "lo enviado queda en el historial");
    }

    @Test
    void laDirectaNoSeAtreveSiCabeUnaDuda() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        Usuario taller = ComoUsuario.usuarioDePrueba(usuarios, Rol.TALLER);
        modelo("AMI", "PO1-DUDA-A");
        modelo("AMI", "PO1-DUDA-B");
        long antes = ordenesDe("PO1-DUDA-A") + ordenesDe("PO1-DUDA-B");

        Directo sinModelo = tipo.directo(contexto("Cambiar la cremallera del bolso negro"), List.of(), QuienEs.de(marta));
        Directo casiElModelo = tipo.directo(contexto("Cambiar la cremallera del PO1-DUDA"), List.of(),
                QuienEs.de(marta));
        Directo dosModelos = tipo.directo(contexto("Igualar el asa del PO1-DUDA-A a la del PO1-DUDA-B"), List.of(),
                QuienEs.de(marta));
        Directo sinTexto = tipo.directo(contexto("  "), List.of(), QuienEs.de(marta));
        Directo delTaller = tipo.directo(contexto("Cambiar el PO1-DUDA-A"), List.of(), QuienEs.de(taller));
        Directo deNadie = tipo.directo(contexto("Cambiar el PO1-DUDA-A"), List.of(), new QuienAcepta(null, null));

        for (Directo directo : List.of(sinModelo, casiElModelo, dosModelos, sinTexto, delTaller, deNadie)) {
            assertFalse(directo.enviado());
            assertFalse(directo.motivo().isBlank(), "siempre se dice por qué");
        }
        assertTrue(sinModelo.motivo().contains("ningún modelo") && casiElModelo.motivo().contains("ningún modelo"),
                "un trozo de referencia no es la referencia");
        assertTrue(dosModelos.motivo().contains("más de un modelo"), dosModelos.motivo());
        assertEquals(antes, ordenesDe("PO1-DUDA-A") + ordenesDe("PO1-DUDA-B"), "y no se ha creado ninguna orden");
    }

    @Test
    void tieneSusFrasesYSuEsquemaEsValido() throws Exception {
        assertTrue(tipo.exigeUsuario(), "se acepta en /app, con usuario");
        assertTrue(tipo.palabrasClaveDirectas().contains("orden directa"));
        assertTrue(tipo.palabrasClave().stream().noneMatch(tipo.palabrasClaveDirectas()::contains),
                "una frase directa no puede ser también la palabra clave de la propuesta");
        JsonNode elemento = mapper.readTree(tipo.esquema()).path("properties").path("elementos").path("items");
        assertEquals(elemento.path("properties").size(), elemento.path("required").size());
        assertTrue(elemento.path("properties").path("razones").path("items").path("enum").toString()
                .contains("FORNITURAS"), "las razones admitidas son las del yml");
        assertTrue(tipo.instrucciones().contains("FORNITURAS: Fornituras"));
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void laDirectaConDosModelosNoSeEnviaAunqueElTextoNombreAUnCliente() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        modelo("AMI", "PO1X1");
        modelo("APC", "PO1X2");
        modelo("AMI", "PO1MISMA");
        Long laDeApc = modelo("APC", "PO1MISMA");

        Directo dosModelos = tipo.directo(contexto("El PO1X2 lleva el cierre del PO1X1 de AMI"), List.of(),
                QuienEs.de(marta));
        Directo laMismaEnDosClientes = tipo.directo(contexto("Cambiar el cierre del PO1MISMA de APC"), List.of(),
                QuienEs.de(marta));

        assertFalse(dosModelos.enviado(), "nombrar a un cliente no convierte dos modelos distintos en uno");
        assertTrue(dosModelos.motivo().contains("más de un modelo"), dosModelos.motivo());
        assertTrue(laMismaEnDosClientes.enviado(), "pero sí deshace el empate de la misma referencia en dos clientes");
        assertEquals(laDeApc, laMismaEnDosClientes.datos().path("modeloId").asLong());
    }

    @Test
    void laDirectaSoloIdentificaPorReferenciaNuncaPorNombreDePrototipo() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long prototipo = modelos.save(new Modelo("AMI", null, "PROTO PO1", "Prototipo de PO1", TipoArticulo.BOLSO,
                Etapa.PROTOTIPO, null)).getId();
        modelos.save(new Modelo("AMI", null, "MINI", "Otro prototipo", TipoArticulo.BOLSO, Etapa.PROTOTIPO, null));

        Directo porPalabras = tipo.directo(contexto("Cambiar el asa del proto po1 a 30 cm"), List.of(),
                QuienEs.de(marta));
        Directo palabraCorriente = tipo.directo(contexto("Hacer una versión mini del asa"), List.of(),
                QuienEs.de(marta));
        Casado comoPropuesta = tipo.casar(elemento("", "Proto PO1", "Asa", "Más larga"), contexto(null));

        assertFalse(porPalabras.enviado(), "dos palabras del texto no son una referencia");
        assertFalse(palabraCorriente.enviado());
        assertEquals(prototipo, comoPropuesta.datos().path("modeloId").asLong(),
                "en la propuesta, que la mira una persona, el nombre de prototipo exacto sí vale");
    }

    @Test
    void laReferenciaConLaPielDentroEsLaDeSuModelo() {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        Long deAmi = modelo("AMI", "PO1AMI9");
        Long deApc = modelo("APC", "F61PO1");

        Casado propuesta = tipo.casar(elemento("", "po1ami9.al0103", "Asa", "Más larga"), contexto(null));
        Directo directa = tipo.directo(contexto("Cambiar la cremallera del PXCBC-F61PO1 por una dorada"), List.of(),
                QuienEs.de(marta));

        assertEquals(deAmi, propuesta.datos().path("modeloId").asLong(), "ULL027.AL0103 es el modelo ULL027");
        assertTrue(directa.enviado(), directa.motivo());
        assertEquals(deApc, directa.datos().path("modeloId").asLong(), "y PXCBC-F67008, el modelo F67008 de APC");
    }

    @Test
    void losLogosDeLaFirmaNoVanAlTallerComoFotos() throws Exception {
        Usuario marta = ComoUsuario.usuarioDePrueba(usuarios, Rol.DESPACHO);
        modelo("AMI", "PO1LOGO");

        Directo directo = tipo.directo(contexto("Cambiar el cierre del PO1LOGO"), List.of(
                new DocumentoEntrada(1L, "logo-firma.png", "image/png", imagen(120, 60, "png")),
                new DocumentoEntrada(1L, "foto del cierre.jpg", "image/jpeg", imagen(640, 480, "jpg"))),
                QuienEs.de(marta));

        assertTrue(directo.enviado(), directo.motivo());
        String detalle = mapper.valueToTree(modificaciones.detalle(Long.valueOf(directo.resultado()
                .substring("modificacion:".length())))).toString();
        assertTrue(detalle.contains("foto del cierre"), detalle);
        assertFalse(detalle.contains("logo-firma"), "una imagen de menos de 300 px es un logo, no una foto del cambio");
    }

    private static byte[] imagen(int ancho, int alto, String formato) throws Exception {
        java.io.ByteArrayOutputStream salida = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(ancho, alto,
                java.awt.image.BufferedImage.TYPE_INT_RGB), formato, salida);
        return salida.toByteArray();
    }

    // --- Ayudas ---

    private ObjectNode elemento(String cliente, String modelo, String titulo, String texto, String... razones) {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.putArray("documentos").add(1);
        elemento.put("cliente", cliente).put("modelo", modelo).put("titulo", titulo).put("texto", texto);
        var lista = elemento.putArray("razones");
        for (String razon : razones) {
            lista.add(razon);
        }
        elemento.putArray("avisos");
        return elemento;
    }

    private static ContextoEntrada contexto(String instruccion) {
        return new ContextoEntrada(instruccion, "Marta");
    }

    private static List<String> revisables(Casado casado) {
        return casado.avisos().stream().filter(AvisoPropuesta::revisar).map(AvisoPropuesta::campo).toList();
    }

    private Long modelo(String cliente, String codigo) {
        return modelos.findByClienteAndCodigo(cliente, codigo)
                .orElseGet(() -> modelos.save(new Modelo(cliente, codigo, "Bolso PO1", TipoArticulo.BOLSO))).getId();
    }

    private long ordenesDe(String codigo) {
        Long modeloId = modelos.findByClienteAndCodigo("AMI", codigo).orElseThrow().getId();
        return ordenes.findAll().stream().filter(orden -> modeloId.equals(orden.getModeloId())).count();
    }

    private static UsuarioActual actual(Usuario usuario) {
        return new UsuarioActual(usuario.getId(), usuario.getNombre(), usuario.getRol(), null);
    }

    private static DocumentoEntrada pdf(String nombre) {
        return new DocumentoEntrada(1L, nombre, "application/pdf", DoblesPropuestas.pdf(1));
    }
}
