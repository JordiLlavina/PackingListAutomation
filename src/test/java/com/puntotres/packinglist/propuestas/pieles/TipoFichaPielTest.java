package com.puntotres.packinglist.propuestas.pieles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.config.BibliotecaPielesProperties;
import com.puntotres.packinglist.persistence.FichaPiel;
import com.puntotres.packinglist.persistence.OrigenFicha;
import com.puntotres.packinglist.persistence.PrecioPiel;
import com.puntotres.packinglist.persistence.Proveedor;
import com.puntotres.packinglist.propuestas.persistence.DocumentoEntrada;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;
import com.puntotres.packinglist.propuestas.tipo.FotoElegida;
import com.puntotres.packinglist.service.pieles.BibliotecaPieles;
import com.puntotres.packinglist.service.pieles.BibliotecaPieles.Tramo;
import com.puntotres.packinglist.testutil.FotosDePrueba;

/**
 * El tipo «ficha de piel» contra la biblioteca de verdad: lo que Java decide
 * con lo que el modelo ha copiado (casar) y lo que escribe cuando una persona
 * acepta. Cada test usa su proveedor {@code PROP …}: la base es la de toda la
 * suite. Los animales y tipos se cogen de la lista configurada, sin fijar
 * ninguno.
 */
@SpringBootTest
class TipoFichaPielTest {

    private static final ContextoEntrada SIN_CONTEXTO = new ContextoEntrada(null, null);

    @Autowired
    private TipoFichaPiel tipo;

    @Autowired
    private BibliotecaPieles biblioteca;

    @Autowired
    private BibliotecaPielesProperties listas;

    @Autowired
    private ObjectMapper mapper;

    // --- Casar ---

    @Test
    void proveedorExactoSeReconoceYUnoParecidoSeProponeComoNuevo() throws Exception {
        Long conceria = biblioteca.asegurarProveedor("Prop Casa Conceria").getId();

        DatosFichaPiel exacto = datos(tipo.casar(elemento("""
                {"proveedor": "prop  casa conceria", "nombre": "Napa Uno"}"""), SIN_CONTEXTO));
        assertEquals(conceria, exacto.proveedorId());
        assertEquals("PROP CASA CONCERIA", exacto.proveedor(), "normalizado como lo guarda la biblioteca");
        assertTrue(exacto.proveedoresParecidos().isEmpty());

        Casado parecido = tipo.casar(elemento("""
                {"proveedor": "Prop Casa Conceria SRL", "nombre": "Napa Dos"}"""), SIN_CONTEXTO);
        assertNull(datos(parecido).proveedorId(), "un nombre parecido NO es ese proveedor: nunca se elige solo");
        assertEquals(List.of("PROP CASA CONCERIA"), datos(parecido).proveedoresParecidos());
        AvisoPropuesta aviso = aviso(parecido, "proveedor");
        assertTrue(aviso.revisar() && aviso.texto().contains("PROP CASA CONCERIA"), aviso.texto());
        assertTrue(parecido.titulo().contains("proveedor nuevo"), parecido.titulo());

        Casado nuevo = tipo.casar(elemento("""
                {"proveedor": "Zzprop Sin Parecidos", "nombre": "Napa Tres"}"""), SIN_CONTEXTO);
        assertTrue(nuevo.avisos().stream().noneMatch(a -> a.campo().equals("proveedor")),
                "un proveedor nuevo sin parecidos no es un aviso: lo dice el título");
        assertTrue(nuevo.titulo().contains("proveedor nuevo: ZZPROP SIN PARECIDOS"), nuevo.titulo());
    }

    @Test
    void unaPielQueYaExisteEsUnaActualizacionConLoQueHay() throws Exception {
        FichaPiel ficha = biblioteca.crear("Prop Existente", "Alpaca Existente", null, null).ficha();
        biblioteca.guardar(ficha.getId(), Map.of("grueso", "1,2-1,4", "comentarios", "Lo que ya se sabía"));

        Casado casado = tipo.casar(elemento("""
                {"proveedor": "PROP EXISTENTE", "nombre": "alpaca  existente", "gruesoMinimo": 1.0,
                 "gruesoMaximo": 1.2, "gruesoUnidad": "mm"}"""), SIN_CONTEXTO);

        DatosFichaPiel datos = datos(casado);
        assertEquals(ficha.getId(), datos.fichaId());
        assertEquals("1,2-1,4", datos.actual().get("grueso"), "lo que hay guardado, para enseñarlo al lado");
        assertEquals("Lo que ya se sabía", datos.actual().get("comentarios"));
        assertEquals("1-1,2", datos.grueso(), "y lo que trae el documento");
        assertTrue(aviso(casado, "").texto().contains("actualización"));
        assertTrue(casado.titulo().contains("ya está en la biblioteca"), casado.titulo());
    }

    @Test
    void superficieYPrecioPorPieCuadradoSeConviertenConLaCuentaEnElAviso() throws Exception {
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Pies", "nombre": "Napa Pies",
                 "superficieMinima": 18, "superficieMaxima": 22, "superficieUnidad": "sq.ft",
                 "tramos": [{"precio": 4.5, "precioUnidad": "sq.ft", "moneda": "EUR", "minimo": 500,
                             "minimoUnidad": "sq ft", "textoOriginal": "500 sq ft - 4,50 EUR/sq ft"},
                            {"precio": 52, "precioUnidad": "m²", "moneda": "€", "minimo": null,
                             "minimoUnidad": "", "textoOriginal": "stock: 52 €/m²"}]}"""), SIN_CONTEXTO);

        DatosFichaPiel datos = datos(casado);
        assertEquals("1,67-2,04", datos.superficie(), "18 y 22 pies cuadrados entre 10,7639");
        AvisoPropuesta superficie = aviso(casado, "superficie");
        assertFalse(superficie.revisar(), "una conversión hecha informa, no pide revisar");
        assertTrue(superficie.texto().contains("18-22 sq.ft") && superficie.texto().contains("÷ 10,7639"),
                "la cuenta enseña el factor de verdad, sin redondear: " + superficie.texto());

        assertEquals(2, datos.tramos().size());
        assertEquals("48,44", datos.tramos().get(0).precio(), "4,5 € por pie cuadrado por 10,7639");
        assertEquals("46,45", datos.tramos().get(0).moq(), "500 pies cuadrados entre 10,7639");
        assertEquals("52", datos.tramos().get(1).precio(), "lo que ya viene por m² no se toca");
        assertEquals("", datos.tramos().get(1).moq(), "un precio sin mínimo");
        AvisoPropuesta cuenta = aviso(casado, "tramos");
        assertFalse(cuenta.revisar());
        assertTrue(cuenta.texto().contains("× 10,7639") && cuenta.texto().contains("48,44 €/m²"), cuenta.texto());
    }

    @Test
    void unPrecioEnDolaresPorPieNoSeConvierte() throws Exception {
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Dolares", "nombre": "Napa Dolares", "comentarios": "Curtición vegetal.",
                 "superficieMinima": 20, "superficieMaxima": 20, "superficieUnidad": "",
                 "tramos": [{"precio": 5.2, "precioUnidad": "sq.ft", "moneda": "USD", "minimo": null,
                             "minimoUnidad": "", "textoOriginal": "USD 5.20 / sq.ft"},
                            {"precio": 18, "precioUnidad": "kg", "moneda": "EUR", "minimo": 30,
                             "minimoUnidad": "pieles", "textoOriginal": "18 EUR/kg, min. 30 pieles"}]}"""),
                SIN_CONTEXTO);

        DatosFichaPiel datos = datos(casado);
        assertTrue(datos.tramos().isEmpty(), "ni otra moneda ni un precio por kilo se convierten: " + datos.tramos());
        assertEquals("", datos.superficie(), "una superficie sin unidad no se supone en m²");
        List<AvisoPropuesta> deLosPrecios = casado.avisos().stream().filter(a -> a.campo().equals("tramos")).toList();
        assertEquals(2, deLosPrecios.size());
        assertTrue(deLosPrecios.stream().allMatch(AvisoPropuesta::revisar));
        assertTrue(deLosPrecios.get(0).texto().contains("USD"), deLosPrecios.get(0).texto());
        assertTrue(deLosPrecios.get(1).texto().contains("kg") && deLosPrecios.get(1).texto().contains("pieles"),
                deLosPrecios.get(1).texto());
        assertTrue(aviso(casado, "superficie").revisar());
        String comentarios = datos.comentarios();
        assertTrue(comentarios.startsWith("Curtición vegetal."), comentarios);
        assertTrue(comentarios.contains("USD 5.20 / sq.ft") && comentarios.contains("18 EUR/kg, min. 30 pieles")
                && comentarios.contains("Superficie: 20"), "lo que no se convierte no se pierde: " + comentarios);
    }

    @Test
    void animalFueraDeLaListaSeQuedaMarcado() throws Exception {
        String animalBueno = listas.getAnimales().get(listas.getAnimales().size() - 1);

        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Animal", "nombre": "Piel Rara", "animal": "Avestruz prop", "tipo": "%s",
                 "fechaOferta": "marzo de 2027", "gruesoMinimo": 0.12, "gruesoMaximo": 0.14, "gruesoUnidad": "cm"}"""
                .formatted(listas.getTipos().get(0).toUpperCase())), SIN_CONTEXTO);

        DatosFichaPiel datos = datos(casado);
        assertEquals("Avestruz prop", datos.animal(), "se queda en su casilla tal cual, para arreglarlo");
        assertTrue(aviso(casado, "animal").revisar());
        assertEquals(listas.getTipos().get(0), datos.tipo(), "uno de la lista se escribe como en la lista");
        assertTrue(casado.avisos().stream().noneMatch(a -> a.campo().equals("tipo")));
        assertEquals("", datos.fechaPrecios());
        assertTrue(aviso(casado, "fechaPrecios").revisar());
        assertEquals("", datos.grueso(), "un grueso que no viene en mm no se convierte");
        assertTrue(aviso(casado, "grueso").texto().contains("cm"));
        assertNotNull(animalBueno);
    }

    @Test
    void sinProveedorNiNombreSePideEscribirlos() throws Exception {
        Casado casado = tipo.casar(elemento("{\"avisos\": [\"El membrete está cortado\"]}"), SIN_CONTEXTO);

        assertTrue(aviso(casado, "proveedor").revisar());
        assertTrue(aviso(casado, "nombre").revisar());
        assertEquals("El membrete está cortado", aviso(casado, "").texto(), "las dudas del modelo piden revisar");
        assertTrue(aviso(casado, "").revisar());
    }

    // --- Aceptar ---

    @Test
    void aceptarUnaNuevaLaCreaComoAgenteConPreciosDocumentoFotoYBuscada() throws Exception {
        String animal = listas.getAnimales().get(listas.getAnimales().size() - 1);
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Nueva Conceria", "nombre": "Alpaca Nueva", "refProveedor": "an-77",
                 "animal": "%s", "gruesoMinimo": 1.1, "gruesoMaximo": 1.3, "gruesoUnidad": "mm",
                 "superficieMinima": 1.8, "superficieMaxima": 2.2, "superficieUnidad": "m2",
                 "tramos": [{"precio": 45, "precioUnidad": "m2", "moneda": "EUR", "minimo": 50, "minimoUnidad": "m2",
                             "textoOriginal": "50 m2: 45 EUR"}],
                 "stockService": "si", "minimoPorColor": "no", "plazoEntregaDias": 28, "fechaOferta": "2026-11-20",
                 "comentarios": "Acabado mate.", "buscadaPara": "ami",
                 "contactoProveedor": "Luca Prop", "emailProveedor": "luca@prop.test", "paisProveedor": "Italia"}"""
                .formatted(animal)), new ContextoEntrada("para AMI, temporada SS27", "Marta"));

        String resultado = tipo.aceptar(casado.datos(), List.of(documento("ficha-nueva.pdf")),
                List.of(new FotoElegida("piel.jpg", FotosDePrueba.jpeg(400, 300, Color.ORANGE))));

        Long id = Long.valueOf(resultado.substring("ficha_piel:".length()));
        assertEquals("/biblioteca-pieles/" + id, tipo.enlace(resultado));
        FichaPiel ficha = biblioteca.ficha(id).orElseThrow();
        assertEquals(OrigenFicha.AGENTE, ficha.getOrigen());
        assertEquals("ALPACA NUEVA", ficha.getNombre());
        assertEquals("AN-77", ficha.getRefProveedor());
        assertEquals(animal, ficha.getAnimal());
        assertEquals(1.1, ficha.getGruesoMinMm(), 1e-9);
        assertEquals(1.3, ficha.getGruesoMaxMm(), 1e-9);
        assertEquals(2.2, ficha.getSuperficieMaxM2(), 1e-9);
        assertEquals(Boolean.TRUE, ficha.getStockService());
        assertEquals(Boolean.FALSE, ficha.getMoqPorColor());
        assertEquals(28, ficha.getPlazoEntregaDias());
        assertEquals("2026-11-20", ficha.getFechaPrecios().toString());
        assertEquals("Acabado mate.", ficha.getComentarios());
        List<PrecioPiel> precios = biblioteca.preciosDe(id);
        assertEquals(1, precios.size());
        assertEquals(45.0, precios.get(0).getPrecioEurM2(), 1e-9);
        assertEquals(50.0, precios.get(0).getMoqM2(), 1e-9);
        assertEquals(List.of("ficha-nueva.pdf"),
                biblioteca.documentosDe(id).stream().map(d -> d.nombreFichero()).toList());
        assertEquals(1, biblioteca.fotosDe(id).size());
        assertTrue(biblioteca.recorrido(id).stream().anyMatch(paso -> "AMI".equals(paso.cliente())
                && "Buscada".equals(paso.que())), biblioteca.recorrido(id).toString());
        Proveedor proveedor = biblioteca.proveedor(ficha.getProveedorId()).orElseThrow();
        assertEquals("Luca Prop", proveedor.getContacto());
        assertEquals("luca@prop.test", proveedor.getEmail());
        assertEquals("Italia", proveedor.getPais());
    }

    @Test
    void sinAnimalNoSePoneElDePartida() throws Exception {
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Sin Animal", "nombre": "Piel Sin Animal"}"""), SIN_CONTEXTO);

        Long id = idDe(tipo.aceptar(casado.datos(), List.of(), List.of()));

        assertEquals("", biblioteca.ficha(id).orElseThrow().getAnimal(),
                "si el documento no dice el animal no se rellena con el primero de la lista");
    }

    @Test
    void aceptarUnaExistenteSoloRellenaHuecosYNoTocaLosPrecios() throws Exception {
        FichaPiel ficha = biblioteca.crear("Prop Huecos", "Napa Huecos", null, null).ficha();
        Long id = ficha.getId();
        biblioteca.guardar(id, Map.of("grueso", "1,2", "comentarios", "Comentario de siempre"));
        biblioteca.guardarPrecios(id, List.of(new Tramo(100.0, 40.0)));
        biblioteca.guardarCampoProveedor(ficha.getProveedorId(), "email", "viejo@prop.test");

        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Huecos", "nombre": "Napa Huecos", "gruesoMinimo": 1.6, "gruesoMaximo": 1.6,
                 "gruesoUnidad": "mm", "superficieMinima": 2, "superficieMaxima": 2, "superficieUnidad": "m2",
                 "comentarios": "Comentario del documento", "plazoEntregaDias": 21,
                 "tramos": [{"precio": 55, "precioUnidad": "m2", "moneda": "EUR", "minimo": 10, "minimoUnidad": "m2",
                             "textoOriginal": "10 m2: 55"}],
                 "emailProveedor": "nuevo@prop.test", "telefonoProveedor": "+39 055 000"}"""), SIN_CONTEXTO);

        assertEquals("ficha_piel:" + id, tipo.aceptar(casado.datos(), List.of(), List.of()));

        FichaPiel despues = biblioteca.ficha(id).orElseThrow();
        assertEquals(OrigenFicha.MANUAL, despues.getOrigen(), "una piel que ya existía conserva su origen");
        assertEquals(1.2, despues.getGruesoMinMm(), 1e-9, "lo que tenía valor no se pisa");
        assertEquals("Comentario de siempre", despues.getComentarios());
        assertEquals(2.0, despues.getSuperficieMinM2(), 1e-9, "los huecos sí se rellenan");
        assertEquals(21, despues.getPlazoEntregaDias());
        List<PrecioPiel> precios = biblioteca.preciosDe(id);
        assertEquals(1, precios.size());
        assertEquals(40.0, precios.get(0).getPrecioEurM2(), 1e-9, "los precios no se sustituyen sin marcarlo");
        Proveedor proveedor = biblioteca.proveedor(despues.getProveedorId()).orElseThrow();
        assertEquals("viejo@prop.test", proveedor.getEmail(), "el contacto del proveedor solo rellena huecos");
        assertEquals("+39 055 000", proveedor.getTelefono());
    }

    @Test
    void conPisarYSustituirPreciosSiCambia() throws Exception {
        Long id = biblioteca.crear("Prop Pisar", "Napa Pisar", null, null).ficha().getId();
        biblioteca.guardar(id, Map.of("grueso", "1,2", "comentarios", "Se queda"));
        biblioteca.guardarPrecios(id, List.of(new Tramo(100.0, 40.0)));
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Pisar", "nombre": "Napa Pisar", "gruesoMinimo": 1.6, "gruesoMaximo": 1.8,
                 "gruesoUnidad": "mm", "comentarios": "No entra",
                 "tramos": [{"precio": 55, "precioUnidad": "m2", "moneda": "EUR", "minimo": 10, "minimoUnidad": "m2",
                             "textoOriginal": "10 m2: 55"}]}"""), SIN_CONTEXTO);
        ObjectNode marcados = casado.datos().deepCopy();
        marcados.putArray("pisar").add("grueso");
        marcados.put("sustituirPrecios", true);

        tipo.aceptar(marcados, List.of(), List.of());

        FichaPiel despues = biblioteca.ficha(id).orElseThrow();
        assertEquals(1.6, despues.getGruesoMinMm(), 1e-9, "el campo marcado sí se cambia");
        assertEquals(1.8, despues.getGruesoMaxMm(), 1e-9);
        assertEquals("Se queda", despues.getComentarios(), "y el que no se marcó, no");
        List<PrecioPiel> precios = biblioteca.preciosDe(id);
        assertEquals(1, precios.size());
        assertEquals(55.0, precios.get(0).getPrecioEurM2(), 1e-9, "los tramos se sustituyen enteros");
    }

    @Test
    void siLaPielSeCreoEntretantoNoSeAcepta() throws Exception {
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Carrera", "nombre": "Napa Carrera"}"""), SIN_CONTEXTO);
        assertNull(datos(casado).fichaId());

        biblioteca.crear("Prop Carrera", "Napa Carrera", null, null);

        IllegalStateException fallo = assertThrows(IllegalStateException.class,
                () -> tipo.aceptar(casado.datos(), List.of(), List.of()));
        assertTrue(fallo.getMessage().contains("ya está en la biblioteca"), fallo.getMessage());
        assertNotNull(datos(tipo.refrescar(casado.datos())).fichaId(),
                "al volver a abrir la propuesta ya se ve como actualización");
    }

    @Test
    void unDatoQueNoValeNoDejaNadaAMedias() throws Exception {
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Invalida", "nombre": "Napa Invalida"}"""), SIN_CONTEXTO);
        ObjectNode malos = casado.datos().deepCopy();
        malos.put("grueso", "gordito");

        IllegalArgumentException fallo = assertThrows(IllegalArgumentException.class,
                () -> tipo.aceptar(malos, List.of(), List.of()));
        assertTrue(fallo.getMessage().contains("gordito"), fallo.getMessage());
    }

    // --- Hallazgos de la revisión final ---

    @Test
    void actualizarUnaPielSinPreciosGuardaLosDelDocumento() throws Exception {
        Long id = biblioteca.crear("Prop Sin Precios", "Napa Sin Precios", null, null).ficha().getId();
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Sin Precios", "nombre": "Napa Sin Precios",
                 "tramos": [{"precio": 55, "precioUnidad": "m2", "moneda": "EUR", "minimo": 10, "minimoUnidad": "m2",
                             "textoOriginal": "10 m2: 55"}]}"""), SIN_CONTEXTO);
        assertNotNull(datos(casado).fichaId());

        tipo.aceptar(casado.datos(), List.of(), List.of());

        List<PrecioPiel> precios = biblioteca.preciosDe(id);
        assertEquals(1, precios.size(), "una piel sin ningún precio guardado tiene un hueco: los del documento lo "
                + "rellenan, sin tener que marcar nada");
        assertEquals(55.0, precios.get(0).getPrecioEurM2(), 1e-9);
    }

    @Test
    void buscadaParaSoloSaleDeLaIndicacionDeQuienManda() throws Exception {
        String leido = "{\"proveedor\": \"Prop Buscada\", \"nombre\": \"Napa Buscada\", \"buscadaPara\": \"AMI\"}";

        assertEquals("", datos(tipo.casar(elemento(leido), SIN_CONTEXTO)).buscadaPara(),
                "sin indicación de quien manda, lo que diga el documento no apunta un cliente");
        assertEquals("", datos(tipo.casar(elemento(leido), new ContextoEntrada("  ", "Marta"))).buscadaPara());
        assertEquals("AMI", datos(tipo.casar(elemento(leido), new ContextoEntrada("para AMI", "Marta")))
                .buscadaPara());
    }

    @Test
    void elPrecioDelDocumentoNoSeRedondeaNiAlEnsenarLaCuentaNiAlGuardarlo() throws Exception {
        Casado casado = tipo.casar(elemento("""
                {"proveedor": "Prop Decimales", "nombre": "Napa Decimales",
                 "tramos": [{"precio": 3.875, "precioUnidad": "sq.ft", "moneda": "EUR", "minimo": null,
                             "minimoUnidad": "", "textoOriginal": ""},
                            {"precio": 41.875, "precioUnidad": "m2", "moneda": "EUR", "minimo": 12.5,
                             "minimoUnidad": "m2", "textoOriginal": ""}]}"""), SIN_CONTEXTO);

        assertTrue(aviso(casado, "tramos").texto().contains("3,875 €/sq.ft × 10,7639 = 41,71 €/m²"),
                "la cuenta cita el precio del documento con todos sus decimales: " + aviso(casado, "tramos").texto());
        assertEquals("41,875", datos(casado).tramos().get(1).precio(), "lo que ya viene por m² se guarda tal cual");
        assertEquals("12,5", datos(casado).tramos().get(1).moq());
    }

    // --- Lo que se le manda al modelo ---

    @Test
    void elEsquemaEsJsonValidoYNoPasaDe16Uniones() throws Exception {
        JsonNode esquema = mapper.readTree(tipo.esquema());

        List<String> uniones = new ArrayList<>();
        comprobar(esquema, "", uniones);
        assertTrue(uniones.size() <= 16, "la API admite 16 campos con unión de tipos y hay " + uniones);
        assertTrue(esquema.path("properties").path("elementos").path("items").path("properties").has("documentos"));
        JsonNode animales = esquema.at("/properties/elementos/items/properties/animal/enum");
        assertEquals(listas.getAnimales().size() + 1, animales.size(), "los de la lista y el vacío");
        assertTrue(tipo.instrucciones().contains(String.join(", ", listas.getTipos())),
                "las listas cerradas van en las instrucciones");
    }

    /** Todo objeto del esquema cierra sus propiedades, las pide todas, y solo los números admiten null. */
    private static void comprobar(JsonNode nodo, String ruta, List<String> uniones) {
        if (nodo.path("type").isArray()) {
            uniones.add(ruta);
            assertTrue(List.of("number", "integer").contains(nodo.path("type").get(0).asText()),
                    ruta + ": solo los números admiten null");
        }
        if ("object".equals(nodo.path("type").asText())) {
            assertFalse(nodo.path("additionalProperties").asBoolean(true), ruta + " admite propiedades de más");
            List<String> propiedades = new ArrayList<>();
            nodo.path("properties").fieldNames().forEachRemaining(propiedades::add);
            List<String> requeridas = new ArrayList<>();
            nodo.path("required").forEach(nombre -> requeridas.add(nombre.asText()));
            assertEquals(propiedades, requeridas, ruta + ": todas las propiedades son obligatorias");
        }
        for (Iterator<Map.Entry<String, JsonNode>> hijos = nodo.path("properties").properties().iterator(); hijos.hasNext(); ) {
            Map.Entry<String, JsonNode> hijo = hijos.next();
            comprobar(hijo.getValue(), ruta + "/" + hijo.getKey(), uniones);
        }
        if (nodo.has("items")) {
            comprobar(nodo.path("items"), ruta + "[]", uniones);
        }
    }

    // --- Ayudas ---

    /** Un elemento como lo devolvería el modelo: todas las claves del esquema, vacías salvo las que se dan. */
    private ObjectNode elemento(String dados) throws Exception {
        ObjectNode elemento = mapper.createObjectNode();
        JsonNode propiedades = mapper.readTree(tipo.esquema()).at("/properties/elementos/items/properties");
        for (Iterator<Map.Entry<String, JsonNode>> campos = propiedades.properties().iterator(); campos.hasNext(); ) {
            Map.Entry<String, JsonNode> campo = campos.next();
            JsonNode tipoDelCampo = campo.getValue().path("type");
            if (tipoDelCampo.isArray()) {
                elemento.putNull(campo.getKey());
            } else if ("array".equals(tipoDelCampo.asText())) {
                elemento.putArray(campo.getKey());
            } else {
                elemento.put(campo.getKey(), "");
            }
        }
        elemento.setAll((ObjectNode) mapper.readTree(dados));
        return elemento;
    }

    private DatosFichaPiel datos(Casado casado) throws Exception {
        return datos(casado.datos());
    }

    private DatosFichaPiel datos(ObjectNode datos) throws Exception {
        return mapper.treeToValue(datos, DatosFichaPiel.class);
    }

    /** El primer aviso de ese campo. */
    private static AvisoPropuesta aviso(Casado casado, String campo) {
        return casado.avisos().stream().filter(aviso -> aviso.campo().equals(campo)).findFirst()
                .orElseThrow(() -> new AssertionError("No hay aviso de «" + campo + "» en " + casado.avisos()));
    }

    private static DocumentoEntrada documento(String nombre) {
        return new DocumentoEntrada(1L, nombre, "application/pdf", new byte[] {'%', 'P', 'D', 'F', '-'});
    }

    private static Long idDe(String resultado) {
        return Long.valueOf(resultado.substring(resultado.indexOf(':') + 1));
    }
}
