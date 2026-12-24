package com.puntotres.packinglist.service.cargamodelos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.puntotres.packinglist.modelos.service.Documentos;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.Etapa;
import com.puntotres.packinglist.persistence.FicheroExcel;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ResumenFoto;
import com.puntotres.packinglist.service.cargamodelos.EdicionModelo.EdicionColor;
import com.puntotres.packinglist.service.cargamodelos.EdicionModelo.EdicionFoto;
import com.puntotres.packinglist.service.cargamodelos.EdicionModelo.EdicionPiel;
import com.puntotres.packinglist.service.cargamodelos.LecturaOrigen.ArticuloLeido;
import com.puntotres.packinglist.service.cargamodelos.ModeloEnCarga.EstadoModelo;
import com.puntotres.packinglist.service.cargamodelos.ModeloEnCarga.FotoEnCarga;
import com.puntotres.packinglist.service.cargamodelos.ModeloEnCarga.PielEnCarga;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos.CampoArticulo;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos.CampoModelo;
import com.puntotres.packinglist.service.catalogo.FotosCatalogo;

/**
 * Editar un modelo entero desde el catálogo («Editar» en /catalogo): el panel de la batería con un
 * solo modelo, que además deja QUITAR lo guardado. Contra el catálogo de verdad; cada test usa sus
 * propias referencias (ED…), porque la base es la de toda la suite.
 */
@SpringBootTest
class EdicionModeloTest {

    @Autowired
    private ConstructorLote constructor;
    @Autowired
    private CargadorModelos cargador;
    @Autowired
    private CatalogoModelos catalogo;
    @Autowired
    private FotosCatalogo fotosCatalogo;
    @Autowired
    private Documentos documentos;
    @Autowired
    private ArchivoTemporadas temporadas;

    @TempDir
    Path directorio;

    private static byte[] jpeg(Color color) throws Exception {
        BufferedImage imagen = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        var lienzo = imagen.createGraphics();
        lienzo.setColor(color);
        lienzo.fillRect(0, 0, 40, 30);
        lienzo.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "jpg", salida);
        return salida.toByteArray();
    }

    private Long temporada(String nombre) {
        return temporadas.guardar(null, "AMI", nombre, (FicheroExcel) null, null).getId();
    }

    /** Un modelo con dos pieles, dos colores en la primera, dos fotos, un documento y una temporada. */
    private Long modeloCompleto(String codigo, Long temporadaId) throws Exception {
        Long id = catalogo.asegurarModelo("AMI", codigo, "BOLSO " + codigo).getId();
        catalogo.asegurarArticulo("AMI", codigo + ".AL8001");
        catalogo.asegurarArticulo("AMI", codigo + ".AL8002");
        catalogo.guardarCampo("AMI", codigo + ".AL8001", CampoArticulo.FORRO, "BADANA", false);
        catalogo.asegurarColor("AMI", codigo + ".AL8001", "8001");
        catalogo.asegurarColor("AMI", codigo + ".AL8001", "8002");
        fotosCatalogo.guardar(id, "una.jpg", jpeg(Color.RED));
        fotosCatalogo.guardar(id, "otra.jpg", jpeg(Color.BLUE));
        documentos.guardar(id, "ficha.pdf", "application/pdf", "%PDF-1.4 falso".getBytes(), null);
        catalogo.vincularTemporada(id, temporadaId);
        return id;
    }

    /** El panel entero tal como lo manda la pantalla, partiendo de lo que el modelo tiene en el lote. */
    private static EdicionModelo panel(ModeloEnCarga modelo, List<EdicionPiel> pieles, List<EdicionFoto> fotos,
                                       List<Long> temporadas, List<Long> documentosQuitados) {
        return new EdicionModelo(modelo.cliente, modelo.codigo, modelo.nombrePrototipo, modelo.temporadaId,
                modelo.nombre, modelo.tipo.name(), modelo.etapa.name(), pieles, fotos, temporadas, documentosQuitados);
    }

    private static EdicionPiel tal(PielEnCarga piel) {
        return new EdicionPiel(piel.referencia, piel.nombrePiel, piel.forro, piel.combinaciones, piel.medidaCaja,
                piel.unidadesPorCaja, piel.pesoNetoUnidadKg, piel.bolsaTela, piel.etiquetaInterior, piel.colores.stream()
                .map(color -> new EdicionColor(color.codigo, color.descripcion, color.colorPiel, color.colorForro,
                        color.coloresCombinacion)).toList());
    }

    private static List<EdicionFoto> todasSeleccionadas(ModeloEnCarga modelo) {
        return modelo.fotos.stream().map(foto -> new EdicionFoto(foto.id, true)).toList();
    }

    @Test
    void abrirloTraeElModeloEnteroDelCatalogo() throws Exception {
        Long temporadaId = temporada("ED TRAE 1");
        Long id = modeloCompleto("ED100", temporadaId);

        LoteCarga lote = constructor.paraEditar(id, directorio);

        assertEquals(OrigenCarga.EDICION, lote.origen());
        ModeloEnCarga modelo = lote.modelos().get(0);
        assertTrue(modelo.edicion);
        assertEquals(id, modelo.modeloId);
        assertEquals("Bolso ED100", modelo.nombre);
        assertEquals(List.of("ED100.AL8001", "ED100.AL8002"),
                modelo.pieles.stream().map(piel -> piel.referencia).sorted().toList());
        PielEnCarga primera = modelo.piel("ED100.AL8001").orElseThrow();
        assertTrue(primera.existe);
        assertEquals("BADANA", primera.forro);
        assertEquals(2, primera.colores.size());
        assertEquals(2, modelo.fotos.size());
        assertTrue(modelo.fotos.stream().allMatch(foto -> foto.origen == FotoEnCarga.Origen.GUARDADA
                && foto.seleccionada));
        assertEquals(1, modelo.documentos.size());
        assertEquals(List.of(temporadaId), modelo.temporadas);
        assertTrue(constructor.faltan(lote, modelo).isEmpty());
        assertTrue(modelo.quitados().isEmpty());
    }

    @Test
    void guardarSoloEscribeLoTocadoYNoPisaLoQueOtroCambioMientrasTanto() throws Exception {
        Long id = modeloCompleto("ED110", temporada("ED TOCADO 1"));
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);

        // Mientras se edita, alguien cambia el forro en la tabla del catálogo.
        catalogo.guardarCampo("AMI", "ED110.AL8001", CampoArticulo.FORRO, "SERRAJE", false);

        constructor.aplicar(lote, modelo, new EdicionModelo(null, null, null, null, "Nombre nuevo", null, "SMS",
                null, null));
        CargadorModelos.ResumenCarga resumen = cargador.guardarEdicion(lote);

        assertEquals(1, resumen.modelosCompletados());
        Modelo guardado = catalogo.modelo("AMI", "ED110").orElseThrow();
        assertEquals("Nombre Nuevo", guardado.getNombre());
        assertEquals(Etapa.SMS, guardado.getEtapa());
        assertEquals("SERRAJE", catalogo.articulo("AMI", "ED110.AL8001").orElseThrow().getForro(),
                "el forro no se ha tocado en el panel: lo de la otra pestaña se queda");
        assertTrue(lote.modelos().isEmpty(), "guardado, el modelo sale del lote");
    }

    @Test
    void loQuitadoEnElPanelSeBorraAlGuardar() throws Exception {
        Long temporadaId = temporada("ED QUITAR 1");
        Long otraTemporada = temporada("ED QUITAR 2");
        Long id = modeloCompleto("ED120", temporadaId);
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);
        PielEnCarga primera = modelo.piel("ED120.AL8001").orElseThrow();
        Long documentoId = modelo.documentos.get(0).id;

        // Se quita la segunda piel, el color 8002 de la primera, la primera foto y el documento, y el
        // modelo pasa de una temporada a otra.
        EdicionPiel sinUnColor = new EdicionPiel(primera.referencia, null, null, null, null, null, null, null, null,
                List.of(new EdicionColor("8001", null, null, null, null)));
        FotoEnCarga primeraFoto = modelo.fotos.get(0);
        FotoEnCarga segundaFoto = modelo.fotos.get(1);
        constructor.aplicar(lote, modelo, panel(modelo, List.of(sinUnColor),
                List.of(new EdicionFoto(primeraFoto.id, false), new EdicionFoto(segundaFoto.id, true)),
                List.of(otraTemporada), List.of(documentoId)));

        assertEquals(List.of("la piel ED120.AL8002", "1 color", "1 foto", "1 documento"), modelo.quitados());
        cargador.guardarEdicion(lote);

        assertTrue(catalogo.articulo("AMI", "ED120.AL8002").isEmpty(), "la piel quitada se ha borrado");
        assertEquals(List.of("8001"), catalogo.coloresDe("AMI", "ED120.AL8001").stream()
                .map(color -> color.getCodigoColor()).toList());
        List<ResumenFoto> fotos = fotosCatalogo.de(id);
        assertEquals(1, fotos.size());
        assertEquals(segundaFoto.fotoCatalogoId, fotos.get(0).id());
        assertTrue(fotos.get(0).principal(), "la que queda es la principal");
        assertTrue(documentos.de(id).isEmpty());
        assertEquals(List.of(otraTemporada), catalogo.temporadasDeModelo(id));
    }

    @Test
    void volverAEscribirUnaPielQuitadaLaRecuperaConLoGuardado() throws Exception {
        Long id = modeloCompleto("ED130", temporada("ED RECUPERA 1"));
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);
        PielEnCarga segunda = modelo.piel("ED130.AL8002").orElseThrow();
        PielEnCarga primera = modelo.piel("ED130.AL8001").orElseThrow();

        constructor.aplicar(lote, modelo, panel(modelo, List.of(tal(segunda)), null, null, null));
        assertEquals(List.of("ED130.AL8001"), List.copyOf(modelo.pielesQuitadas));

        // La pantalla la vuelve a añadir escribiendo su referencia: llega sin datos.
        constructor.aplicar(lote, modelo, panel(modelo, List.of(tal(segunda),
                new EdicionPiel("ED130.AL8001", null, null, null, null, null, null, null, null, null)), null, null, null));

        assertTrue(modelo.pielesQuitadas.isEmpty());
        PielEnCarga recuperada = modelo.piel("ED130.AL8001").orElseThrow();
        assertTrue(recuperada.existe);
        assertEquals("BADANA", recuperada.forro, "vuelve con lo que tiene guardado");
        assertEquals(primera.colores.size(), recuperada.colores.size());
        cargador.guardarEdicion(lote);
        assertTrue(catalogo.articulo("AMI", "ED130.AL8001").isPresent());
    }

    @Test
    void laReferenciaYLaTemporadaDeAltaNoSeCambianAlEditar() throws Exception {
        Long id = modeloCompleto("ED140", temporada("ED IDENTIDAD 1"));
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);

        constructor.aplicar(lote, modelo, new EdicionModelo("APC", "OTRA999", "PROTO", 12345L, null, null, null,
                null, null));

        assertEquals("ED140", modelo.codigo);
        assertEquals("AMI", modelo.cliente);
        assertEquals(id, modelo.modeloId);
    }

    @Test
    void sinNombreNoSeGuardaYElModeloSigueEnElLote() throws Exception {
        Long id = modeloCompleto("ED150", temporada("ED FALTA 1"));
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);
        constructor.aplicar(lote, modelo, new EdicionModelo(null, null, null, null, " ", null, null, null, null));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> cargador.guardarEdicion(lote));

        assertTrue(error.getMessage().contains("nombre"), error.getMessage());
        assertEquals(EstadoModelo.PENDIENTE, modelo.estado());
        assertEquals(1, lote.modelos().size());
        assertEquals("BOLSO ED150", catalogo.modelo("AMI", "ED150").orElseThrow().getNombre());
    }

    @Test
    void enLaBateriaLoGuardadoSigueSinPoderQuitarse() throws Exception {
        Long id = modeloCompleto("ED160", temporada("ED BATERIA 1"));
        catalogo.guardarCampoModelo("AMI", "ED160", CampoModelo.NOMBRE, "YA ESTABA");
        LoteCarga lote = constructor.deExcel(OrigenCarga.TEMPORADA, "AMI", null,
                new LecturaOrigen(List.of(new ArticuloLeido("ED160.AL8001", "ED160", "AL8001", "", "", "",
                        List.of(), List.of())), Map.of(), List.of()), CarpetaModelos.Lectura.vacia(), directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);
        assertFalse(modelo.edicion);

        constructor.aplicar(lote, modelo, new EdicionModelo(null, null, null, null, null, null, null, List.of(),
                modelo.fotos.stream().map(foto -> new EdicionFoto(foto.id, false)).toList()));

        assertEquals(2, modelo.pieles.size(), "las pieles del catálogo no se quitan en la batería");
        assertTrue(modelo.fotos.stream().allMatch(foto -> foto.seleccionada), "ni sus fotos");
        assertTrue(modelo.pielesQuitadas.isEmpty());
        constructor.marcar(lote, modelo, EstadoModelo.ACEPTADO);
        cargador.cargar(lote);
        assertEquals(2, fotosCatalogo.de(id).size());
        assertTrue(catalogo.articulo("AMI", "ED160.AL8002").isPresent());
    }

    @Test
    void unaTemporadaDeOtroClienteNoSeVincula() throws Exception {
        Long id = modeloCompleto("ED170", temporada("ED AJENA 1"));
        Long deApc = temporadas.guardar(null, "APC", "ED AJENA APC", (FicheroExcel) null, null).getId();
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);
        List<Long> antes = List.copyOf(modelo.temporadas);

        constructor.aplicar(lote, modelo, panel(modelo, null, null,
                java.util.stream.Stream.concat(antes.stream(), java.util.stream.Stream.of(deApc)).toList(), null));

        assertEquals(antes, modelo.temporadas);
        assertFalse(modelo.tocado("temporadas"));
    }

    @Test
    void lasFotosSeOrdenanArrastrandoYLaPrimeraEsLaPrincipal() throws Exception {
        Long id = modeloCompleto("ED180", temporada("ED ORDEN 1"));
        LoteCarga lote = constructor.paraEditar(id, directorio);
        ModeloEnCarga modelo = lote.modelos().get(0);
        List<EdicionFoto> alReves = todasSeleccionadas(modelo).reversed();

        constructor.aplicar(lote, modelo, panel(modelo, null, alReves, null, null));
        cargador.guardarEdicion(lote);

        List<ResumenFoto> fotos = fotosCatalogo.de(id);
        assertEquals("otra.jpg", fotos.get(0).nombreFichero());
        assertTrue(fotos.get(0).principal());
    }
}
