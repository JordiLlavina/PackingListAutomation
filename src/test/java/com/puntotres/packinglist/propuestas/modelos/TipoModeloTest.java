package com.puntotres.packinglist.propuestas.modelos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.modelos.api.dto.ModeloFicha;
import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.seguridad.UsuarioActual;
import com.puntotres.packinglist.modelos.service.Modelos;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.Etapa;
import com.puntotres.packinglist.persistence.FicheroExcel;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.propuestas.DoblesPropuestas;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoAceptar;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.propuestas.tipo.QuienAcepta;

/**
 * Los dos tipos que dan de alta un modelo: lo que Java decide al casar (el
 * cliente y la temporada solo si son exactos, si el modelo ya existe) y lo que
 * hace aceptar, contra la app de modelos de verdad. Las claves de este test
 * empiezan por {@code PM1}: la base es la de toda la suite.
 */
@SpringBootTest
class TipoModeloTest {

    private static final ContextoEntrada SIN_INDICACION = new ContextoEntrada(null, "Marta");

    @Autowired
    private TipoPrototipo prototipo;

    @Autowired
    private TipoModeloNuevo modeloNuevo;

    @Autowired
    private Modelos modelos;

    @Autowired
    private ArchivoTemporadas temporadas;

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void elClienteYLaTemporadaSoloCasanSiSonExactos() throws Exception {
        Long temporada = temporada("PM1 SS27");

        Casado exacto = prototipo.casar(elemento("ami", "", "Proto pm1 a", "pm1ss27"), SIN_INDICACION);
        Casado parecido = prototipo.casar(elemento("Ami Parisien", "", "PROTO PM1 B", "PM1 SS28"), SIN_INDICACION);

        assertEquals("AMI", exacto.datos().path("cliente").asText(), "la clave del catálogo, sin mirar mayúsculas");
        assertEquals(temporada, exacto.datos().path("temporadaId").asLong());
        assertEquals("PROTO PM1 A", exacto.datos().path("nombrePrototipo").asText(), "en mayúsculas, como se guarda");
        assertEquals(Etapa.PROTOTIPO.name(), exacto.datos().path("etapa").asText());
        assertTrue(revisables(exacto).isEmpty(), "todo ha casado: " + exacto.avisos());

        assertEquals("", parecido.datos().path("cliente").asText(), "parecerse no es ser: no se elige cliente");
        assertEquals("Ami Parisien", parecido.datos().path("clienteLeido").asText(), "pero se enseña lo leído");
        assertTrue(parecido.datos().path("temporadaId").isNull());
        assertTrue(revisables(parecido).contains("cliente") && revisables(parecido).contains("temporada"),
                parecido.avisos().toString());
    }

    @Test
    void aceptarUnPrototipoLoDaDeAltaConSuFichaYSusFotos() throws Exception {
        temporada("PM1 ALTA");
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);
        ObjectNode datos = prototipo.casar(elemento("AMI", "", "PROTO PM1 ALTA", "PM1 ALTA"), SIN_INDICACION).datos();
        datos.put("nombre", "Bolso de prueba");

        String resultado = prototipo.aceptar(datos, List.of(pdf("ficha pm1.pdf"), imagen("suelta.jpg")),
                List.of(new FotoElegida("pagina 1.jpg", jpeg())), ContextoAceptar.de(QuienEs.de(marta)));

        Long id = Long.valueOf(resultado.substring("modelo:".length()));
        assertEquals("/app/modelos/" + id, prototipo.enlace(resultado));
        ModeloFicha ficha = modelos.ficha(id);
        assertEquals("PROTO PM1 ALTA", ficha.modelo().nombrePrototipo());
        assertEquals(Etapa.PROTOTIPO, ficha.modelo().etapa());
        assertEquals(List.of("PM1 ALTA"), ficha.temporadas());
        assertEquals(List.of("ficha pm1.pdf"), ficha.documentos().stream().map(doc -> doc.nombre()).toList(),
                "la ficha técnica queda en el modelo; la imagen suelta no es un documento");
        assertEquals(1, ficha.fotos().size(), "y solo la foto elegida entra en la galería");
    }

    @Test
    void unModeloQueYaExisteAceptadoSinTocarNadaSoloRecibeLaFicha() throws Exception {
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);
        Modelo original = modelos.darDeAlta(new Modelos.AltaManual("AMI", null, "PM1-EXISTE", null, "Original", null,
                Etapa.PRODUCCION), actual(marta));

        Casado casado = modeloNuevo.casar(elemento("AMI", "pm1-existe", "", ""), SIN_INDICACION);

        assertEquals(original.getId(), casado.datos().path("modeloId").asLong());
        assertTrue(casado.titulo().contains("ya existe"), casado.titulo());
        assertTrue(String.valueOf(modeloNuevo.modeloDeRevision(casado.datos()).get("existente"))
                .contains("PM1-EXISTE"), "y la pantalla sabe cuál es, para decirlo");
        assertEquals(Etapa.PRODUCCION.name(), casado.datos().path("etapa").asText(),
                "el formulario parte de la etapa que tiene, no de la de partida del tipo (Muestras)");
        assertEquals("Original", casado.datos().path("nombre").asText(), "y de su nombre, si la ficha no dice otro");

        String resultado = modeloNuevo.aceptar(casado.datos(), List.of(pdf("ficha nueva.pdf")), List.of(),
                ContextoAceptar.de(QuienEs.de(marta)));

        assertEquals("modelo:" + original.getId(), resultado);
        ModeloFicha ficha = modelos.ficha(original.getId());
        assertEquals("Original", ficha.modelo().nombre(), "sin tocar nada, el nombre que tenía no cambia");
        assertEquals(Etapa.PRODUCCION, ficha.modelo().etapa(), "ni su etapa");
        assertEquals(1, ficha.documentos().size());
    }

    @Test
    void loQueSeCambiaDeUnModeloQueYaExisteSeGuardaAlAceptar() throws Exception {
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);
        Modelo original = modelos.darDeAlta(new Modelos.AltaManual("AMI", null, "PM1-EXISTE2", null, "Original", null,
                Etapa.PROTOTIPO), actual(marta));
        ObjectNode datos = modeloNuevo.casar(elemento("AMI", "PM1-EXISTE2", "", ""), SIN_INDICACION).datos();
        datos.put("nombre", "Otro nombre");
        datos.put("etapa", Etapa.SMS.name());
        datos.put("tipoArticulo", "CINTURON");

        modeloNuevo.aceptar(datos, List.of(), List.of(), ContextoAceptar.de(QuienEs.de(marta)));

        ModeloFicha ficha = modelos.ficha(original.getId());
        assertEquals("Otro nombre", ficha.modelo().nombre(), "todos los campos se editan, también de uno que existe");
        assertEquals(Etapa.SMS, ficha.modelo().etapa());
        assertEquals("CINTURON", ficha.modelo().tipo().name());
    }

    @Test
    void siAlguienLoCreaEntreAbrirYAceptarNoSeEscribeYAlReabrirSeVe() throws Exception {
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);
        ObjectNode datos = modeloNuevo.casar(elemento("AMI", "PM1-CARRERA", "", ""), SIN_INDICACION).datos();
        assertTrue(datos.path("modeloId").isNull());
        Modelo deOtro = modelos.darDeAlta(new Modelos.AltaManual("AMI", null, "PM1-CARRERA", null, null, null, null),
                actual(marta));

        IllegalStateException choque = assertThrows(IllegalStateException.class, () -> modeloNuevo.aceptar(datos,
                List.of(pdf("ficha.pdf")), List.of(), ContextoAceptar.de(QuienEs.de(marta))));

        assertTrue(choque.getMessage().contains("ya existe AMI PM1-CARRERA"), choque.getMessage());
        assertTrue(modelos.ficha(deOtro.getId()).documentos().isEmpty(), "no se le ha añadido nada a ciegas");
        assertEquals(deOtro.getId(), modeloNuevo.refrescar(datos).path("modeloId").asLong(),
                "al reabrir la propuesta ya sale como modelo existente");
    }

    @Test
    void conUnUsuarioDelTallerNoSeAcepta() throws Exception {
        Usuario taller = usuario("pm1-taller", Rol.TALLER);
        ObjectNode datos = modeloNuevo.casar(elemento("AMI", "PM1-SIN-USUARIO", "", ""), SIN_INDICACION).datos();

        assertThrows(IllegalArgumentException.class, () -> modeloNuevo.aceptar(datos, List.of(), List.of(),
                ContextoAceptar.de(QuienEs.de(taller))), "un usuario del taller no da de alta modelos");
        assertTrue(modeloNuevo.refrescar(datos).path("modeloId").isNull(), "no se ha creado nada");
    }

    @Test
    void desdeLaPantallaDelMenuSeAceptaSinUsuario() throws Exception {
        assertTrue(modeloNuevo.aceptaSinUsuario() && prototipo.aceptaSinUsuario(),
                "decisión del usuario: se revisan sobre todo en /propuestas, que no tiene login");
        ObjectNode datos = modeloNuevo.casar(elemento("AMI", "PM1-MENU", "", ""), SIN_INDICACION).datos();
        datos.put("etapa", Etapa.PRODUCCION.name());

        String resultado = modeloNuevo.aceptar(datos, List.of(pdf("ficha.pdf")), List.of(),
                ContextoAceptar.SIN_USUARIO);

        var ficha = modelos.ficha(Long.valueOf(resultado.substring("modelo:".length())));
        assertEquals("PM1-MENU", ficha.modelo().codigo());
        assertEquals(Etapa.PRODUCCION, ficha.modelo().etapa(), "la etapa de los tres botones");
        assertEquals(1, ficha.documentos().size(), "con su ficha técnica");
    }

    @Test
    void elModeloNuevoExigeReferenciaYNaceEnMuestras() throws Exception {
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);
        Casado sinReferencia = modeloNuevo.casar(elemento("AMI", "", "", ""), SIN_INDICACION);
        assertTrue(revisables(sinReferencia).contains("referencia"), sinReferencia.avisos().toString());
        assertThrows(IllegalArgumentException.class, () -> modeloNuevo.aceptar(sinReferencia.datos(), List.of(),
                List.of(), ContextoAceptar.de(QuienEs.de(marta))));

        Casado conReferencia = modeloNuevo.casar(elemento("AMI", "PM1-NUEVO", "", ""), SIN_INDICACION);
        assertFalse(revisables(conReferencia).contains("temporada"), "con referencia puede nacer sin temporada");
        String resultado = modeloNuevo.aceptar(conReferencia.datos(), List.of(), List.of(),
                ContextoAceptar.de(QuienEs.de(marta)));

        assertEquals(Etapa.SMS, modelos.ficha(Long.valueOf(resultado.substring("modelo:".length()))).modelo().etapa());
    }

    @Test
    void elEsquemaEsJsonValidoYNoTieneUniones() throws Exception {
        for (TipoModelo tipo : List.of(prototipo, modeloNuevo)) {
            JsonNode esquema = mapper.readTree(tipo.esquema());
            JsonNode elemento = esquema.path("properties").path("elementos").path("items");
            assertEquals(elemento.path("properties").size(), elemento.path("required").size(),
                    "la salida estructurada pide todas las propiedades como obligatorias");
            List<String> uniones = new ArrayList<>();
            elemento.path("properties").fields().forEachRemaining(campo -> {
                if (campo.getValue().path("type").isArray()) {
                    uniones.add(campo.getKey());
                }
            });
            assertTrue(uniones.isEmpty(), "la API limita las uniones de tipo: aquí no hace falta ninguna");
            assertTrue(tipo.exigeUsuario() && tipo.fotosDePaginas() && tipo.admiteFotos());
        }
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void laReferenciaConLaPielDentroSeGuardaComoLaDelModelo() throws Exception {
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);

        Casado casado = modeloNuevo.casar(elemento("AMI", "pm1ref9.al0038", "", ""), SIN_INDICACION);

        assertEquals("PM1REF9", casado.datos().path("referencia").asText(),
                "ULL027.AL0103 es el artículo: el modelo es ULL027, y es lo que se da de alta");
        assertTrue(casado.avisos().stream().anyMatch(aviso -> !aviso.revisar() && aviso.campo().equals("referencia")
                && aviso.texto().contains("PM1REF9.AL0038")), "y se dice qué ponía: " + casado.avisos());

        // Aunque la persona vuelva a teclear la referencia entera en la casilla, el modelo no nace con la piel dentro.
        casado.datos().put("referencia", "PM1REF9.AL0038");
        String resultado = modeloNuevo.aceptar(casado.datos(), List.of(), List.of(),
                ContextoAceptar.de(QuienEs.de(marta)));
        assertEquals("PM1REF9", modelos.ficha(Long.valueOf(resultado.substring("modelo:".length()))).modelo().codigo());
        assertEquals(Long.valueOf(resultado.substring("modelo:".length())),
                modeloNuevo.casar(elemento("AMI", "PM1REF9.AL0999", "", ""), SIN_INDICACION).datos().path("modeloId")
                        .asLong(), "y otra piel del mismo modelo ya lo encuentra");
    }

    @Test
    void laFichaConLaReferenciaDefinitivaDeUnPrototipoQueYaExisteSeLaAsigna() throws Exception {
        Usuario marta = usuario("pm1-despacho", Rol.DESPACHO);
        Long temporada = temporada("PM1 DEFINITIVA");
        Modelo prototipoQueHabia = modelos.darDeAlta(new Modelos.AltaManual("AMI", temporada, null, "PROTO PM1 DEF",
                "Con su historial", null, null), actual(marta));

        Casado casado = modeloNuevo.casar(elemento("AMI", "PM1-DEF", "Proto PM1 Def", "PM1 DEFINITIVA"),
                SIN_INDICACION);

        assertEquals(prototipoQueHabia.getId(), casado.datos().path("modeloId").asLong(),
                "es el prototipo de siempre, que por fin tiene referencia: no un modelo nuevo");
        String resultado = modeloNuevo.aceptar(casado.datos(), List.of(pdf("ficha definitiva.pdf")), List.of(),
                ContextoAceptar.de(QuienEs.de(marta)));

        assertEquals("modelo:" + prototipoQueHabia.getId(), resultado);
        ModeloFicha ficha = modelos.ficha(prototipoQueHabia.getId());
        assertEquals("PM1-DEF", ficha.modelo().codigo(), "se le asigna la referencia");
        assertEquals("PROTO PM1 DEF", ficha.modelo().nombrePrototipo(), "sin perder por qué nombre se le conocía");
        assertEquals("Con su historial", ficha.modelo().nombre());
        assertEquals(1, ficha.documentos().size());
    }

    // --- Ayudas ---

    private ObjectNode elemento(String cliente, String referencia, String nombrePrototipo, String temporada) {
        ObjectNode elemento = mapper.createObjectNode();
        elemento.putArray("documentos").add(1);
        elemento.put("cliente", cliente).put("referencia", referencia).put("nombrePrototipo", nombrePrototipo)
                .put("nombre", "").put("temporada", temporada).put("tipoArticulo", "").put("piel", "Napa")
                .put("color", "Negro").put("comentarios", "");
        elemento.putArray("avisos");
        return elemento;
    }

    private static List<String> revisables(Casado casado) {
        return casado.avisos().stream().filter(AvisoPropuesta::revisar).map(AvisoPropuesta::campo).toList();
    }

    private Long temporada(String nombre) {
        return temporadas.guardar(null, "AMI", nombre, (FicheroExcel) null, null).getId();
    }

    private Usuario usuario(String login, Rol rol) {
        return usuarios.todos().stream().filter(existente -> login.equalsIgnoreCase(existente.getLogin())).findFirst()
                .orElseGet(() -> usuarios.crear(new Usuarios.Alta("PM1 " + rol, login, "prueba", rol)));
    }

    private static UsuarioActual actual(Usuario usuario) {
        return new UsuarioActual(usuario.getId(), usuario.getNombre(), usuario.getRol(), null);
    }

    private static DocumentoEntrada pdf(String nombre) {
        return new DocumentoEntrada(1L, nombre, "application/pdf", DoblesPropuestas.pdf(1));
    }

    private static DocumentoEntrada imagen(String nombre) throws Exception {
        return new DocumentoEntrada(1L, nombre, "image/jpeg", jpeg());
    }

    private static byte[] jpeg() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB), "jpg", salida);
        return salida.toByteArray();
    }
}
