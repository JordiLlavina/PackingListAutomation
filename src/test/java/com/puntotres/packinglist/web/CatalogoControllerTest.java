package com.puntotres.packinglist.web;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.puntotres.packinglist.model.CajaData;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.TemporadaGuardada;
import com.puntotres.packinglist.persistence.TipoArticulo;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos.CampoArticulo;
import com.puntotres.packinglist.service.corte.ArticuloCorte;
import com.puntotres.packinglist.service.corte.ColorCorte;
import com.puntotres.packinglist.service.corte.PedidoCorte;
import com.puntotres.packinglist.service.corte.ReferenciaCorte;

/**
 * La pantalla del catálogo de modelos: una tabla por cliente con una fila por
 * artículo agrupada por modelo, que se edita celda a celda por fetch y se
 * filtra por temporada. Cada test usa referencias propias (ULL93x).
 */
@SpringBootTest
@AutoConfigureMockMvc
class CatalogoControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CatalogoModelos catalogo;

    @Autowired
    private ArchivoTemporadas archivo;

    @Autowired
    private com.puntotres.packinglist.service.catalogo.FotosCatalogo fotosCatalogo;

    @Autowired
    private com.puntotres.packinglist.persistence.ModeloRepository modelos;

    @SuppressWarnings("unchecked")
    private List<FilaCatalogoVista> filas(MvcResult resultado) {
        return (List<FilaCatalogoVista>) resultado.getModelAndView().getModel().get("filas");
    }

    private FilaCatalogoVista filaDe(List<FilaCatalogoVista> filas, String modelo) {
        return filas.stream().filter(fila -> modelo.equals(fila.codigoModelo())).findFirst().orElseThrow();
    }

    @Test
    void laTablaEnsenaLosPrototiposSinCodigoConSuEtapa() throws Exception {
        modelos.save(new com.puntotres.packinglist.persistence.Modelo("AMI", null, "PROTO Z", null,
                TipoArticulo.BOLSO, com.puntotres.packinglist.persistence.Etapa.PROTOTIPO, null));
        catalogo.asegurarArticulo("AMI", "ULL960.AL0001");

        MvcResult resultado = mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PROTO Z")))
                .andExpect(content().string(containsString("data-etapa=\"PROTOTIPO\"")))
                .andExpect(content().string(containsString("data-etapa=\"PRODUCCION\"")))
                .andExpect(content().string(containsString("Se edita en la app de modelos")))
                .andReturn();

        FilaCatalogoVista proto = filas(resultado).stream()
                .filter(fila -> "PROTO Z".equals(fila.nombreVisible())).findFirst().orElseThrow();
        assertNull(proto.codigoModelo());
        assertEquals("PROTOTIPO", proto.etapa());
        assertEquals("PRODUCCION", filaDe(filas(resultado), "ULL960").etapa());
    }

    @Test
    void elMenuEnlazaElCatalogo() throws Exception {
        mvc.perform(get("/menu"))
                .andExpect(content().string(containsString("href=\"/catalogo\"")))
                .andExpect(content().string(containsString("Catálogo de modelos")));
    }

    @Test
    void laPantallaAgrupaLosArticulosPorModelo() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL950.AL0001");
        catalogo.asegurarArticulo("AMI", "ULL950.AL0002");

        MvcResult resultado = mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andExpect(status().isOk())
                .andReturn();

        FilaCatalogoVista fila = filaDe(filas(resultado), "ULL950");
        assertEquals(2, fila.articulos().size());
        assertEquals(List.of("ULL950.AL0001", "ULL950.AL0002"),
                fila.articulos().stream().map(FilaCatalogoVista.ArticuloVista::referencia).toList());
        assertEquals("AL0001", fila.articulos().get(0).refPiel());
    }

    @Test
    void filtraPorTemporada() throws Exception {
        TemporadaGuardada temporada = archivo.guardar(null, "AMI", "CAT-PANTALLA", "p.xlsx", new byte[] {1});
        catalogo.incorporar("AMI", new PedidoCorte(List.of(new ArticuloCorte(
                new ReferenciaCorte("ULL951.AL0001", "ULL951", "AL0001"),
                List.of(new ColorCorte("001", "BLACK", 2)))), List.of()), temporada.getId());
        catalogo.asegurarArticulo("AMI", "ULL952.AL0001");

        List<FilaCatalogoVista> filtradas = filas(mvc.perform(get("/catalogo")
                .param("cliente", "AMI").param("temporada", String.valueOf(temporada.getId()))).andReturn());

        assertTrue(filtradas.stream().anyMatch(fila -> "ULL951".equals(fila.codigoModelo())));
        assertFalse(filtradas.stream().anyMatch(fila -> "ULL952".equals(fila.codigoModelo())));
        assertEquals(List.of("CAT-PANTALLA"), filaDe(filtradas, "ULL951").temporadas());
        assertEquals("001", filaDe(filtradas, "ULL951").articulos().get(0).colores().get(0).codigoColor());
    }

    @Test
    void conUnaTemporadaElegidaSePuedenQuitarSusModelos() throws Exception {
        TemporadaGuardada temporada = archivo.guardar(null, "AMI", "CAT-QUITAR-PANTALLA", "p.xlsx", new byte[] {1});
        catalogo.incorporar("AMI", new PedidoCorte(List.of(new ArticuloCorte(
                new ReferenciaCorte("ULL953.AL0001", "ULL953", "AL0001"),
                List.of(new ColorCorte("001", "BLACK", 2)))), List.of()), temporada.getId());

        mvc.perform(get("/catalogo").param("cliente", "AMI").param("temporada", String.valueOf(temporada.getId())))
                .andExpect(content().string(containsString("Quitar los modelos de la temporada CAT-QUITAR-PANTALLA")));

        mvc.perform(post("/catalogo/temporada/quitar-modelos")
                        .param("cliente", "AMI").param("temporada", String.valueOf(temporada.getId())))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI&temporada=" + temporada.getId()))
                .andExpect(flash().attribute("mensaje", containsString("1 borrado")));

        assertTrue(catalogo.modelo("AMI", "ULL953").isEmpty());
    }

    @Test
    void sinTemporadaElegidaNoSeOfreceQuitarModelos() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL954.AL0001");

        mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("quitar-modelos"))));
    }

    @Test
    void unaTemporadaDeOtroClienteNoFiltra() throws Exception {
        // El selector de cliente envía el formulario entero, con la temporada
        // del cliente anterior: esa no es de este y no puede dejar la tabla vacía.
        TemporadaGuardada deOtro = archivo.guardar(null, "KAMI", "CAT-AJENA", null,
                new com.puntotres.packinglist.persistence.FicheroExcel("p.xlsx", new byte[] {1}));
        catalogo.asegurarArticulo("AMI", "ULL959.AL0001");

        MvcResult resultado = mvc.perform(get("/catalogo").param("cliente", "AMI")
                .param("temporada", String.valueOf(deOtro.getId()))).andReturn();

        assertEquals(null, resultado.getModelAndView().getModel().get("temporadaId"));
        assertTrue(filas(resultado).stream().anyMatch(fila -> "ULL959".equals(fila.codigoModelo())));
    }

    @Test
    void guardarUnaCeldaContestaJsonConLasPropagadas() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL953.AL0001");
        catalogo.asegurarArticulo("AMI", "ULL953.AL0002");

        mvc.perform(post("/catalogo/articulo/celda").param("cliente", "AMI")
                        .param("referencia", "ULL953.AL0001").param("campo", "UNIDADES_POR_CAJA").param("valor", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.propagadas[0].referencia").value("ULL953.AL0002"))
                .andExpect(jsonPath("$.propagadas[0].anterior").value(""));

        assertEquals(7, catalogo.articulo("AMI", "ULL953.AL0002").orElseThrow().getUnidadesPorCaja());
    }

    @Test
    void unValorInvalidoDa400ConMensaje() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL954.AL0001");

        mvc.perform(post("/catalogo/articulo/celda").param("cliente", "AMI")
                        .param("referencia", "ULL954.AL0001").param("campo", "UNIDADES_POR_CAJA").param("valor", "siete"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.mensaje").value(containsString("entero")));
    }

    @Test
    void elTipoDelModeloEsInformativo() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL955.AL0001");

        mvc.perform(post("/catalogo/modelo/celda").param("cliente", "AMI")
                        .param("codigo", "ULL955").param("campo", "TIPO").param("valor", "CINTURON"))
                .andExpect(status().isOk());

        assertEquals(TipoArticulo.CINTURON, catalogo.modelo("AMI", "ULL955").orElseThrow().getTipo());
        assertEquals("CINTURON", filaDe(filas(mvc.perform(get("/catalogo").param("cliente", "AMI")).andReturn()),
                "ULL955").tipo());
        assertFalse(CajaData.esCinturon("ULL955.AL0001"), "el packing sigue mandando por el prefijo UBL");
    }

    @Test
    void nuevoArticuloSinPielAvisa() throws Exception {
        mvc.perform(post("/catalogo/articulo/nuevo").param("cliente", "APC").param("referencia", "F63099"))
                .andExpect(redirectedUrl("/catalogo?cliente=APC"))
                .andExpect(flash().attribute("aviso", containsString("sin piel")));

        assertTrue(catalogo.articulo("APC", "F63099").isPresent());
    }

    @Test
    void losColoresDelArticuloSeEditanYSeAnaden() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL956.AL0001");

        mvc.perform(post("/catalogo/color/nuevo").param("cliente", "AMI")
                        .param("referencia", "ULL956.AL0001").param("codigoColor", "001"))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"));
        mvc.perform(post("/catalogo/color/celda").param("cliente", "AMI").param("referencia", "ULL956.AL0001")
                        .param("codigoColor", "001").param("campo", "COLOR_FORRO").param("valor", "negro"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        FilaCatalogoVista.ColorVista color = filaDe(filas(mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andReturn()), "ULL956").articulos().get(0).colores().get(0);
        assertEquals("001", color.codigoColor());
        assertEquals("NEGRO", color.colorForro());
    }

    @Test
    void borrarUnModeloLoQuitaDeLaPantalla() throws Exception {
        catalogo.asegurarArticulo("AMI", "ULL957.AL0001");

        mvc.perform(post("/catalogo/modelo/borrar").param("cliente", "AMI").param("codigo", "ULL957"))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"))
                .andExpect(flash().attribute("mensaje", containsString("ULL957")));

        assertTrue(catalogo.modelo("AMI", "ULL957").isEmpty());
    }

    @Test
    void sinClienteLaPantallaPideElegirUno() throws Exception {
        mvc.perform(get("/catalogo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Elige un cliente")));
    }

    // --- Fotos ---

    @Test
    void laFotoSeSirveComoJpeg() throws Exception {
        catalogo.asegurarModelo("AMI", "ULL960", "");
        byte[] jpeg = com.puntotres.packinglist.testutil.FotosDePrueba.jpeg(20, 20, java.awt.Color.RED);
        Long id = fotosCatalogo.guardar("AMI", "ULL960", "a.jpg", jpeg).id();

        byte[] servida = mvc.perform(get("/catalogo/foto/{id}", id))
                .andExpect(status().isOk())
                .andExpect(content().contentType(org.springframework.http.MediaType.IMAGE_JPEG))
                .andReturn().getResponse().getContentAsByteArray();
        org.junit.jupiter.api.Assertions.assertArrayEquals(jpeg, servida);
        mvc.perform(get("/catalogo/foto/{id}", 999999L)).andExpect(status().isNotFound());
    }

    @Test
    void subirUnaFotoLaGuardaReducidaYComoPrincipal() throws Exception {
        catalogo.asegurarModelo("AMI", "ULL961", "");
        byte[] grande = com.puntotres.packinglist.testutil.FotosDePrueba.jpeg(2000, 1000, java.awt.Color.BLUE);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/catalogo/foto/subir")
                        .file(new org.springframework.mock.web.MockMultipartFile("fotos", "grande.jpg", "image/jpeg", grande))
                        .param("cliente", "AMI").param("codigo", "ULL961"))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"))
                .andExpect(flash().attribute("mensaje", containsString("1 foto")));

        var guardadas = fotosCatalogo.de("AMI", "ULL961");
        assertEquals(1, guardadas.size());
        assertTrue(guardadas.get(0).principal());
        java.awt.image.BufferedImage leida = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                fotosCatalogo.conBytes(guardadas.get(0).id()).orElseThrow().getJpeg()));
        assertTrue(Math.max(leida.getWidth(), leida.getHeight())
                <= com.puntotres.packinglist.service.corte.ReductorImagen.LADO_MAXIMO, "reducida como en el corte");
        assertEquals(1, filaDe(filas(mvc.perform(get("/catalogo").param("cliente", "AMI")).andReturn()), "ULL961")
                .fotos().size());
    }

    @Test
    void borrarLaPrincipalPasaElTestigoYMarcarCambiaLaPrincipal() throws Exception {
        catalogo.asegurarModelo("AMI", "ULL962", "");
        Long a = fotosCatalogo.guardar("AMI", "ULL962", "a.jpg",
                com.puntotres.packinglist.testutil.FotosDePrueba.jpeg(20, 20, java.awt.Color.RED)).id();
        Long b = fotosCatalogo.guardar("AMI", "ULL962", "b.jpg",
                com.puntotres.packinglist.testutil.FotosDePrueba.jpeg(20, 20, java.awt.Color.BLUE)).id();

        mvc.perform(post("/catalogo/foto/principal").param("cliente", "AMI").param("codigo", "ULL962")
                        .param("id", String.valueOf(b)))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"));
        assertEquals(b, filaDe(filas(mvc.perform(get("/catalogo").param("cliente", "AMI")).andReturn()), "ULL962")
                .fotoPrincipalId());

        mvc.perform(post("/catalogo/foto/borrar").param("cliente", "AMI").param("id", String.valueOf(b)))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"));
        assertEquals(a, filaDe(filas(mvc.perform(get("/catalogo").param("cliente", "AMI")).andReturn()), "ULL962")
                .fotoPrincipalId());
    }

    @Test
    void laCabeceraLlevaLasVistasYLosChipsDeColumnas() throws Exception {
        // La tabla (y sus data-col) solo se pinta si el cliente tiene algún modelo.
        catalogo.asegurarArticulo("AMI", "ULL958.AL0001");
        String pagina = mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(pagina.contains("data-vista=\"packaging\"") && pagina.contains("data-vista=\"corte\"")
                && pagina.contains("data-vista=\"fotos\"") && pagina.contains("data-vista=\"todo\""), "las vistas");
        assertTrue(pagina.contains("id=\"columnasActivas\"") && pagina.contains("chip-anadir"), "los chips");
        assertTrue(pagina.contains("id=\"buscar\""), "el buscador");
        assertTrue(pagina.contains("data-col=\"unidades\"") && pagina.contains("data-col=\"forro\""),
                "las columnas se marcan por nombre para poder ocultarlas");
    }

    /**
     * Un modelo que solo va en temporadas inactivas no sale si no se marca
     * «Mostrar temporadas inactivas»; uno que va también en una activa, o que
     * no va en ninguna, sale siempre. Las inactivas tampoco salen en el
     * desplegable sin la casilla.
     */
    @Test
    void losModelosDeTemporadasInactivasSoloSalenConLaCasilla() throws Exception {
        Long inactivaA = archivo.guardar(null, "AMI", "CAT-INACTIVA-A", "p.xlsx", new byte[] {1}).getId();
        Long inactivaB = archivo.guardar(null, "AMI", "CAT-INACTIVA-B", "p.xlsx", new byte[] {1}).getId();
        Long activa = archivo.guardar(null, "AMI", "CAT-ACTIVA", "p.xlsx", new byte[] {1}).getId();
        archivo.cambiarActiva(inactivaA, false);
        archivo.cambiarActiva(inactivaB, false);
        catalogo.asegurarArticulo("AMI", "ULL975.AL0001");
        catalogo.asegurarArticulo("AMI", "ULL976.AL0001");
        catalogo.asegurarArticulo("AMI", "ULL977.AL0001");
        catalogo.asegurarArticulo("AMI", "ULL978.AL0001");
        Long soloInactivas = catalogo.modelo("AMI", "ULL975").orElseThrow().getId();
        Long unaDeCada = catalogo.modelo("AMI", "ULL976").orElseThrow().getId();
        Long soloUnaInactiva = catalogo.modelo("AMI", "ULL978").orElseThrow().getId();
        catalogo.vincularTemporada(soloInactivas, inactivaA);
        catalogo.vincularTemporada(soloInactivas, inactivaB);
        catalogo.vincularTemporada(unaDeCada, inactivaA);
        catalogo.vincularTemporada(unaDeCada, activa);
        catalogo.vincularTemporada(soloUnaInactiva, inactivaB);
        // ULL977 no va en ninguna temporada.

        MvcResult sinCasilla = mvc.perform(get("/catalogo").param("cliente", "AMI"))
                .andExpect(status().isOk()).andReturn();
        List<String> vistos = filas(sinCasilla).stream().map(FilaCatalogoVista::codigoModelo).toList();
        assertFalse(vistos.contains("ULL975"), "solo en dos inactivas: no sale");
        assertFalse(vistos.contains("ULL978"), "solo en una inactiva: no sale");
        assertTrue(vistos.contains("ULL976"), "en una inactiva y una activa: sale");
        assertTrue(vistos.contains("ULL977"), "sin temporada: sale");
        String pagina = sinCasilla.getResponse().getContentAsString();
        assertFalse(pagina.contains("<option value=\"" + inactivaA + "\""), "la inactiva no sale en el desplegable");
        assertTrue(pagina.contains("<option value=\"" + activa + "\""), "la activa sí");
        assertTrue(pagina.contains("Mostrar temporadas inactivas"));

        MvcResult conCasilla = mvc.perform(get("/catalogo").param("cliente", "AMI").param("inactivas", "true"))
                .andExpect(status().isOk()).andReturn();
        List<String> todos = filas(conCasilla).stream().map(FilaCatalogoVista::codigoModelo).toList();
        assertTrue(todos.containsAll(List.of("ULL975", "ULL976", "ULL977", "ULL978")));
        assertTrue(conCasilla.getResponse().getContentAsString().contains("CAT-INACTIVA-A (inactiva)"),
                "con la casilla, la inactiva sale en el desplegable y marcada");

        // Filtrar por una inactiva solo vale con la casilla: sin ella no filtra.
        MvcResult porInactiva = mvc.perform(get("/catalogo").param("cliente", "AMI")
                        .param("temporada", String.valueOf(inactivaA)).param("inactivas", "true"))
                .andExpect(status().isOk()).andReturn();
        assertEquals(List.of("ULL975", "ULL976"), filas(porInactiva).stream()
                .map(FilaCatalogoVista::codigoModelo).sorted().toList());
    }

    /** Tocar un modelo con la casilla marcada vuelve al catálogo con ella marcada. */
    @Test
    void lasAccionesVuelvenConLaCasillaMarcada() throws Exception {
        mvc.perform(post("/catalogo/articulo/nuevo").param("cliente", "AMI")
                        .param("referencia", "ULL975.AL0002").param("inactivas", "true"))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI&inactivas=true"));
        mvc.perform(post("/catalogo/articulo/nuevo").param("cliente", "AMI")
                        .param("referencia", "ULL975.AL0003"))
                .andExpect(redirectedUrl("/catalogo?cliente=AMI"));
    }
}
