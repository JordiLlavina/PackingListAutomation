package com.puntotres.packinglist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.model.CajaData;
import com.puntotres.packinglist.model.EnvioInput;

/**
 * Valida la importación contra el JSON real de ejemplo
 * (client-packinglist/packing_list_ami_test.json).
 */
class EnvioImportServiceTest {

    private final EnvioImportService service = new EnvioImportService();

    private EnvioImportado importarJsonDePrueba() throws Exception {
        try (InputStream json = getClass()
                .getResourceAsStream("/client-packinglist/packing_list_ami_test.json")) {
            EnvioInput envio = new ObjectMapper().readValue(json, EnvioInput.class);
            return service.importar(envio);
        }
    }

    @Test
    void expandeLosRangosDeCajasYRellenaLosDatosDeLaReferencia() throws Exception {
        EnvioImportado importado = importarJsonDePrueba();

        assertEquals(3, importado.getDestinos().size());

        // PARIS: rango 1-30 + cajas 31,32 (USL728) y 33,35 en DOS colores de
        // USL737 (caja mixta: el mismo número aparece en ROJO y NOIR) = 36 cajas
        List<CajaData> paris = importado.getDestinos().get(0).getDestino().getCajas();
        assertEquals(36, paris.size());

        CajaData caja30 = paris.get(29);
        assertEquals(30, caja30.getNumeroCaja());
        assertEquals(50, caja30.getCantidad());               // del rango, unidadesPorCaja
        assertEquals("USL728.AL217", caja30.getReferencia());
        assertEquals("NOIR", caja30.getCodigoColor());
        assertEquals("60x40x40", caja30.getTamanoCaja());
        assertEquals("07685", caja30.getNumeroPedido());

        CajaData caja32 = paris.get(31);
        assertEquals(47, caja32.getCantidad());               // caja suelta

        CajaData caja33 = paris.get(32);
        assertEquals("USL737.ACO137", caja33.getReferencia());
        assertEquals("60x40x30", caja33.getTamanoCaja());

        // JAPAN y CHINA
        assertEquals(3, importado.getDestinos().get(1).getDestino().getCajas().size());
        assertEquals(2, importado.getDestinos().get(2).getDestino().getCajas().size());
    }

    @Test
    void montaLosPaletsConSuDestinacion() throws Exception {
        EnvioImportado importado = importarJsonDePrueba();

        assertEquals(3, importado.getDestinos().get(0).getPalets().size());
        assertEquals("PARIS", importado.getDestinos().get(0).getPalets().get(0).getDestino());
        assertEquals(25, importado.getDestinos().get(0).getPalets().get(2).getCajaInicio());
        assertEquals(35, importado.getDestinos().get(0).getPalets().get(2).getCajaFin());
    }

    @Test
    void avisaCuandoLaSumaDeUnidadesNoCuadraConCantidadTotal() throws Exception {
        EnvioImportado importado = importarJsonDePrueba();

        // El JSON de prueba contiene 2 descuadres a propósito:
        // USL728: 30x50+50+47 = 1597 vs cantidadTotal 1897
        // USL737 NOIR: 34+37 = 71 vs cantidadTotal 67
        // Las cajas mixtas 33 y 35 (dos colores de USL737 en la misma caja)
        // ya NO se avisan: un número repetido con contenido distinto es
        // legítimo (colores, tallas de cinturón, canales de APC).
        assertEquals(2, importado.getAvisos().size());
        assertTrue(importado.getAvisos().get(0).contains("1597"));
        assertTrue(importado.getAvisos().get(0).contains("1897"));
        assertTrue(importado.getAvisos().get(1).contains("71"));
        assertTrue(importado.getAvisos().get(1).contains("67"));
    }

    @Test
    void avisaSoloSiSeRepiteLaCombinacionCompletaDeCaja() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            // La misma caja 1 con la MISMA referencia+color+talla+canal.
            referencia.setCajas(List.of(cajaSuelta(1, 50), cajaSuelta(1, 30)));
        });

        EnvioImportado importado = service.importar(envio);

        assertEquals(1, importado.getAvisos().size());
        assertTrue(importado.getAvisos().get(0).contains("más de una vez"));
    }

    @Test
    void sinCantidadTotalNoGeneraAvisoDeDescuadre() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setCajas(List.of(cajaSuelta(1, 50)));
        });

        EnvioImportado importado = service.importar(envio);

        assertTrue(importado.getAvisos().isEmpty());
        assertEquals(1, importado.getDestinos().get(0).getDestino().getCajas().size());
    }

    /**
     * Comportamiento actual, documentado a propósito: un rango invertido
     * (cajaInicio > cajaFin, p. ej. por un error de lectura de imagen) no
     * genera ninguna caja ni ningún aviso. Es un gap conocido y aceptado
     * (no se corrige aquí); este test existe para que un cambio futuro en
     * este comportamiento sea una decisión explícita, no un efecto colateral.
     */
    @Test
    void rangoInvertidoNoGeneraCajasNiAviso() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setCajas(List.of(rango(10, 5, 50)));
        });

        EnvioImportado importado = service.importar(envio);

        assertTrue(importado.getDestinos().get(0).getDestino().getCajas().isEmpty());
        assertTrue(importado.getAvisos().isEmpty());
    }

    @Test
    void propagaTallaModeloLivraisonCodeYCanalALasCajas() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setTalla("100");
            referencia.setModelo("LE NEIGE CLOU");
            referencia.setLivraisonCode("PUN20260717RT1");
            referencia.setCanal("WHOLESALE");
            referencia.setCajas(List.of(cajaSuelta(1, 50)));
        });

        EnvioImportado importado = service.importar(envio);

        CajaData caja = importado.getDestinos().get(0).getDestino().getCajas().get(0);
        assertEquals("100", caja.getTalla());
        assertEquals("LE NEIGE CLOU", caja.getModelo());
        assertEquals("PUN20260717RT1", caja.getLivraisonCode());
        assertEquals("WHOLESALE", caja.getCanal());
    }

    @Test
    void laTallaManuscritaConPrefijoDeTallaSeNormalizaADigitos() {
        // El operario escribe "t75" o "+105" (la t de talla); si se colara,
        // la búsqueda de EAN por TAILLE exacta fallaría en silencio. Una
        // talla no numérica ("U") se respeta tal cual.
        for (String[] caso : new String[][] {
                {"t75", "75"}, {"T85", "85"}, {"+105", "105"},
                {" 95 ", "95"}, {"U", "U"}}) {
            EnvioInput envio = envioConUnaReferencia(referencia -> {
                referencia.setCantidadTotal(null);
                referencia.setTalla(caso[0]);
                referencia.setCajas(List.of(cajaSuelta(1, 50)));
            });
            assertEquals(caso[1], service.importar(envio)
                    .getDestinos().get(0).getDestino().getCajas().get(0).getTalla(),
                    "talla escrita: '" + caso[0] + "'");
        }
    }

    @Test
    void losAvisosDeLaExtraccionLleganComoAvisosDeImportacion() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setCajas(List.of(cajaSuelta(1, 50)));
        });
        envio.setAvisos(List.of("La caja 6 trae dos pesos", "  ", "El 44 está corregido"));

        EnvioImportado importado = service.importar(envio);

        // Los vacíos se descartan; los demás llegan con su prefijo.
        assertEquals(List.of("Lectura de las hojas: La caja 6 trae dos pesos",
                        "Lectura de las hojas: El 44 está corregido"),
                importado.getAvisos());
    }

    @Test
    void propagaElPesoBrutoDelJsonYLoDejaANullCuandoFalta() {
        EnvioInput.CajaRangoInput sueltaConPeso = cajaSuelta(1, 50);
        sueltaConPeso.setPesoBruto(12.5);
        EnvioInput.CajaRangoInput rangoConPeso = rango(2, 3, 40);
        rangoConPeso.setPesoBruto(10.0);
        EnvioInput.CajaRangoInput sinPeso = cajaSuelta(4, 20); // pesoBruto omitido

        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setCajas(List.of(sueltaConPeso, rangoConPeso, sinPeso));
        });

        List<CajaData> cajas = service.importar(envio)
                .getDestinos().get(0).getDestino().getCajas();

        // Caja suelta: el bruto va tal cual; el neto nunca viene en el JSON.
        assertEquals(12.5, cajas.get(0).getPesoBrutoKg());
        assertEquals(null, cajas.get(0).getPesoNetoKg());
        // Rango: cada una de sus cajas hereda el mismo peso bruto.
        assertEquals(10.0, cajas.get(1).getPesoBrutoKg());
        assertEquals(10.0, cajas.get(2).getPesoBrutoKg());
        // Sin pesoBruto: queda a null (pendiente de inferencia/revisión).
        assertEquals(null, cajas.get(3).getPesoBrutoKg());
    }

    @Test
    void losCamposOpcionalesAusentesQuedanANull() throws Exception {
        // El JSON real de ejemplo no trae talla/modelo/livraisonCode/medidas.
        EnvioImportado importado = importarJsonDePrueba();

        CajaData caja = importado.getDestinos().get(0).getDestino().getCajas().get(0);
        assertEquals(null, caja.getTalla());
        assertEquals(null, caja.getModelo());
        assertEquals(null, caja.getLivraisonCode());
        assertEquals(null, importado.getDestinos().get(0).getPalets().get(0).getMedidas());
    }

    @Test
    void propagaLasMedidasYLaTaraDelPalet() {
        EnvioInput.PaletInput palet = new EnvioInput.PaletInput();
        palet.setPalet(1);
        palet.setCajaInicio(1);
        palet.setCajaFin(1);
        palet.setMedidas("80x120x130");
        palet.setTara(8.04);

        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setCajas(List.of(cajaSuelta(1, 50)));
        });
        envio.getDestinos().get(0).setPalets(List.of(palet));

        EnvioImportado importado = service.importar(envio);

        assertEquals("80x120x130",
                importado.getDestinos().get(0).getPalets().get(0).getMedidas());
        assertEquals(8.04, importado.getDestinos().get(0).getPalets().get(0).getTara());
    }

    /**
     * Un artículo que la hoja no asocia a ningún número de caja (un bloque
     * sin "Nº" que la lectura no ha sabido colocar) llegaba con "cajas"
     * vacío y desaparecía: no generaba ninguna CajaData y no salía en la
     * revisión, aunque sus unidades sí van en algún bulto. Tiene que llegar
     * a la tabla, con sus unidades y sin número, para que se teclee a mano.
     */
    @Test
    void unArticuloSinCajasLlegaALaRevisionSinNumeroYConAviso() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setTalla("S");
            referencia.setCantidadTotal(12);
            referencia.setCajas(List.of());
        });

        EnvioImportado importado = service.importar(envio);

        List<CajaData> cajas = importado.getDestinos().get(0).getDestino().getCajas();
        assertEquals(1, cajas.size());
        CajaData caja = cajas.get(0);
        assertEquals(CajaData.SIN_NUMERO_CAJA, caja.getNumeroCaja());
        assertEquals(12, caja.getCantidad());
        assertEquals("USL728.AL217.001", caja.getReferencia());
        assertEquals("S", caja.getTalla());
        assertEquals("60x40x40", caja.getTamanoCaja());
        // Un solo aviso, el que dice qué hacer: el de "no cuadra con
        // cantidadTotal" no aplica, las unidades son justamente esas.
        assertEquals(1, importado.getAvisos().size());
        assertTrue(importado.getAvisos().get(0).contains("sin número de caja"),
                importado.getAvisos().get(0));
    }

    /** Lo mismo cuando el JSON ni siquiera trae el campo "cajas". */
    @Test
    void unArticuloSinCampoCajasTampocoDesaparece() {
        EnvioInput envio = envioConUnaReferencia(referencia -> {
            referencia.setCantidadTotal(null);
            referencia.setCajas(null);
        });

        EnvioImportado importado = service.importar(envio);

        List<CajaData> cajas = importado.getDestinos().get(0).getDestino().getCajas();
        assertEquals(1, cajas.size());
        assertEquals(CajaData.SIN_NUMERO_CAJA, cajas.get(0).getNumeroCaja());
        assertEquals(0, cajas.get(0).getCantidad());
    }

    private static EnvioInput envioConUnaReferencia(
            java.util.function.Consumer<EnvioInput.ReferenciaInput> configurar) {
        EnvioInput.ReferenciaInput referencia = new EnvioInput.ReferenciaInput();
        referencia.setReferencia("USL728.AL217.001");
        referencia.setColor("NOIR");
        referencia.setMedidaCaja("60x40x40");
        referencia.setPedido("07685");
        configurar.accept(referencia);

        EnvioInput.DestinoInput destino = new EnvioInput.DestinoInput();
        destino.setDestino("PARIS");
        destino.setReferencias(List.of(referencia));
        destino.setPalets(List.of());

        EnvioInput envio = new EnvioInput();
        envio.setDestinos(List.of(destino));
        return envio;
    }

    private static EnvioInput.CajaRangoInput cajaSuelta(int numero, int unidades) {
        EnvioInput.CajaRangoInput entrada = new EnvioInput.CajaRangoInput();
        entrada.setCaja(numero);
        entrada.setUnidades(unidades);
        return entrada;
    }

    private static EnvioInput.CajaRangoInput rango(int inicio, int fin, int unidadesPorCaja) {
        EnvioInput.CajaRangoInput entrada = new EnvioInput.CajaRangoInput();
        entrada.setCajaInicio(inicio);
        entrada.setCajaFin(fin);
        entrada.setUnidadesPorCaja(unidadesPorCaja);
        return entrada;
    }
}
