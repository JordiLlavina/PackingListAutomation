package com.puntotres.packinglist.service.etiquetas;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.puntotres.packinglist.model.CajaData;
import com.puntotres.packinglist.model.CajaFisica;
import com.puntotres.packinglist.model.DatosEnvio;
import com.puntotres.packinglist.model.DestinoData;
import com.puntotres.packinglist.model.PaletData;
import com.puntotres.packinglist.service.EnvioImportado;
import com.puntotres.packinglist.service.ExcelGenerado;
import com.puntotres.packinglist.service.etiquetas.ApcEtiquetasExcelBuilder.EtiquetaCajaApc;
import com.puntotres.packinglist.service.etiquetas.ApcEtiquetasExcelBuilder.EtiquetaPaletApc;

/**
 * Etiquetas de caja y palet de APC: cinco destinaciones con plantilla
 * propia (JAPAN, KOREA, USA, WH CROSSLOG y RETAIL); ver ApcEtiquetaLayout.
 * No pide archivos al usuario: los datos estáticos van horneados en cada plantilla,
 * y el Order N° y el Livraison code salen de la propia caja, que ya los trae
 * rellenos del packing list (PedidoCompletionService completa el pedido desde
 * el excel del cliente y ResolutorDestinosPadre estampa el código). Solo se
 * imprime "NOT FOUND" cuando de verdad falten.
 *
 * Una caja física = un numeroCaja; los cinturones (línea con talla, APC no
 * usa el prefijo UBL) agrupan unidades por talla en SIZE/PIECES. El peso es
 * el de la línea líder de cada caja ({@link CajaFisica}) y el del palet, la
 * suma de los de sus cajas más la tara (la de la columna "Palet (Kg)" de la
 * revisión, o {@link PaletData#TARA_DEFECTO_KG} si nadie la ha tecleado).
 */
@Service
public class ApcEtiquetasGenerador implements GeneradorEtiquetasCliente {

    private static final String NO_DISPONIBLE = "NOT FOUND";
    private static final Locale ESPANOL = Locale.forLanguageTag("es-ES");

    private final ApcEtiquetasExcelBuilder builder;

    public ApcEtiquetasGenerador(ApcEtiquetasExcelBuilder builder) {
        this.builder = builder;
    }

    @Override
    public String claveCliente() {
        return "APC";
    }

    @Override
    public boolean soportaDestino(String nombreDestino) {
        return ApcEtiquetaLayout.paraDestino(nombreDestino).isPresent();
    }

    @Override
    public List<CampoEtiquetas> camposRequeridos(List<DestinoData> destinos) {
        return List.of();
    }

    @Override
    public ResultadoEtiquetas generar(List<EnvioImportado.DestinoImportado> destinos,
                                      DatosEnvio envio, Map<String, byte[]> archivos)
            throws IOException {
        ResultadoEtiquetas resultado = new ResultadoEtiquetas();
        for (EnvioImportado.DestinoImportado importado : destinos) {
            DestinoData destino = importado.getDestino();
            Optional<ApcEtiquetaLayout> layout =
                    ApcEtiquetaLayout.paraDestino(destino.getNombreDestino());
            if (layout.isEmpty()) {
                resultado.getDetalle().add(AvisoEtiqueta.deDestino(destino.getNombreDestino(),
                        "sin etiquetas de APC implementadas", "Se omite"));
                continue;
            }
            resultado.getExcels().add(generarDestino(destino, importado.getPalets(),
                    layout.get(), envio, resultado.getDetalle()));
        }
        return resultado;
    }

    private ExcelGenerado generarDestino(DestinoData destino, List<PaletData> palets,
                                         ApcEtiquetaLayout layout, DatosEnvio envio,
                                         List<AvisoEtiqueta> avisos) throws IOException {
        // Una caja física por numeroCaja, en orden ascendente.
        List<CajaFisica> cajasFisicas = CajaFisica.agrupar(destino.getCajas().stream()
                .sorted(Comparator.comparingInt(CajaData::getNumeroCaja))
                .toList());

        List<EtiquetaCajaApc> etiquetas = new ArrayList<>();
        List<CajaData> cajasPendientes = new ArrayList<>();
        int posicion = 0;
        int total = cajasFisicas.size();
        for (CajaFisica caja : cajasFisicas) {
            posicion++;
            etiquetas.add(etiquetaDe(caja, posicion, total,
                    destino.getNombreDestino(), avisos, cajasPendientes));
        }

        List<EtiquetaPaletApc> etiquetasPalet =
                etiquetasDePalet(cajasFisicas, destino, palets, avisos);

        if (destino.getCajas().stream().anyMatch(caja -> caja.getNumeroPalet() == null)) {
            avisos.add(AvisoEtiqueta.deDestino(destino.getNombreDestino(),
                    "hay cajas sin palet asignado", "No salen en ninguna etiqueta de palet"));
        }

        String nombreFichero = ExcelGenerado.nombreXlsx("Etiquetas_APC",
                destino.getNombreDestino(), envio.facturaPara(destino));
        byte[] contenido = builder.generar(layout, etiquetas, etiquetasPalet);
        return new ExcelGenerado(destino.getNombreDestino(), nombreFichero,
                contenido, cajasPendientes);
    }

    private EtiquetaCajaApc etiquetaDe(CajaFisica caja, int posicion, int total,
                                       String nombreDestino, List<AvisoEtiqueta> avisos,
                                       List<CajaData> cajasPendientes) {
        List<CajaData> lineas = caja.lineas();
        CajaData lider = caja.lider();

        List<CajaData> propias = lineas.stream()
                .filter(linea -> claveRefColor(lider).equals(claveRefColor(linea)))
                .toList();

        // Cinturón = línea con talla (APC no usa el prefijo UBL). Las
        // unidades se agrupan por talla, tallas en orden numérico.
        Map<String, Integer> unidadesPorTalla = new LinkedHashMap<>();
        propias.stream()
                .filter(linea -> linea.getTalla() != null)
                .sorted(Comparator.comparingInt(ApcEtiquetasGenerador::tallaNumerica))
                .forEach(linea -> unidadesPorTalla.merge(
                        linea.getTalla(), linea.getCantidad(), Integer::sum));
        boolean cinturones = !unidadesPorTalla.isEmpty();

        // Caja mixta de verdad (varias referencias o colores): la etiqueta ya
        // lleva TODOS los artículos en Order N°, Reference y Colour, así que
        // lo único que se queda corto en una caja de cinturones son SIZE y
        // PIECES BY SIZE, que solo caben para un artículo.
        Set<String> refsColores = new LinkedHashSet<>();
        for (CajaData linea : lineas) {
            refsColores.add(claveRefColor(linea));
        }
        if (refsColores.size() > 1 && cinturones) {
            avisos.add(AvisoEtiqueta.deCaja(nombreDestino, lider.getNumeroCaja(),
                    "Mezcla de referencias/colores",
                    "SIZE y PIECES BY SIZE son solo de " + lider.getReferencia()
                    + " " + lider.getCodigoColor()));
        }

        // Un artículo = referencia + color (y destinación hija, si la caja
        // lleva varias), en el orden del packing list. Los tres campos que lo
        // identifican (Order N°, Reference y Colour) se concatenan con " / "
        // y en el MISMO orden, para poder leer la etiqueta en paralelo: el
        // pedido de la posición n es el de la referencia de la posición n. El
        // Document d'achat de APC es una destinación, un artículo y un color,
        // así que cada artículo de la caja lleva el suyo y quedarse con el de
        // la línea líder ponía en la etiqueta un pedido que no era el de los
        // demás. Por lo mismo, el mismo artículo que va a WHOLESALE y a
        // AUSTRALIA son dos artículos: cada destinación tiene su pedido. Y el
        // mismo modelo con dos pedidos distintos en la caja, también.
        List<ArticuloConPedido> conPedido = articulosConPedido(caja);
        List<ArticuloEtiqueta> articulos = conPedido.stream()
                .map(ArticuloConPedido::articulo)
                .toList();
        String referencia = ArticulosDeCaja.unir(articulos, ArticuloEtiqueta::referencia);
        String colour = ArticulosDeCaja.unir(articulos, ArticuloEtiqueta::codigoColor);
        String orderNumber = ArticulosDeCaja.unirValores(conPedido.stream()
                .map(articulo -> oNoDisponible(articulo.pedido()))
                .toList());

        String size;
        String piezas;
        if (unidadesPorTalla.isEmpty()) {
            // Bolsos: un valor por artículo también en las unidades. SIZE no
            // se concatena: "U / U" no dice nada.
            size = "U";
            piezas = ArticulosDeCaja.unir(articulos, a -> String.valueOf(a.cantidad()));
        } else {
            // Cinturones: las unidades van agrupadas por talla, y solo caben
            // las del artículo líder (ver el aviso de arriba).
            if (unidadesPorTalla.size() == 1) {
                var unica = unidadesPorTalla.entrySet().iterator().next();
                size = unica.getKey();
                piezas = String.valueOf(unica.getValue());
            } else {
                size = String.join("-", unidadesPorTalla.keySet());
                piezas = String.join(",", unidadesPorTalla.entrySet().stream()
                        .map(e -> e.getValue() + "-" + e.getKey()).toList());
            }
        }

        // El peso es de la caja física ENTERA y viene una sola vez, en su
        // línea líder; las demás líneas no aportan peso.
        Double peso = caja.pesoBrutoKg();
        if (peso == null) {
            cajasPendientes.add(lider);
        }
        // El Order N° y el Livraison code los trae ya la caja: el packing list
        // los completó al importar (PedidoCompletionService y
        // ResolutorDestinosPadre). "NOT FOUND" queda solo para cuando falten.
        // El Livraison code sí es uno solo: es de la destinación entera.
        return new EtiquetaCajaApc(orderNumber,
                oNoDisponible(lider.getLivraisonCode()), referencia,
                colour, size, piezas, posicion + " / " + total, kg(peso),
                destinosSiVarios(List.of(caja), nombreDestino));
    }

    /**
     * Las destinaciones hijas de unas cajas ("WHOLESALE / AUSTRALIA"), en el
     * orden del packing list, SOLO si hay más de una; null si todo va a un
     * sitio, y entonces la etiqueta se queda con lo que dice su plantilla.
     * Pasa en WHOLESALE y RETAIL, donde varias hijas comparten fichero y
     * palet, y un bulto puede llevar material de dos. La misma regla vale
     * para la etiqueta de una caja (sus líneas) y para la de un palet (las
     * líneas de todas sus cajas).
     *
     * La hija de una línea es su canal, que es donde la deja
     * ResolutorDestinosPadre al fusionar; una línea sin canal va a la
     * destinación misma.
     */
    private static String destinosSiVarios(List<CajaFisica> cajas, String nombreDestino) {
        Set<String> destinos = new LinkedHashSet<>();
        for (CajaFisica caja : cajas) {
            for (CajaData linea : caja.lineas()) {
                destinos.add(destinoDe(linea, nombreDestino));
            }
        }
        return destinos.size() > 1 ? String.join(" / ", destinos) : null;
    }

    private static String destinoDe(CajaData linea, String nombreDestino) {
        String canal = linea.getCanal();
        String destino = canal == null || canal.isBlank() ? nombreDestino : canal;
        return destino.trim().toUpperCase(Locale.ROOT);
    }

    /** Un artículo de la etiqueta y su número de pedido (null si no lo trae). */
    private record ArticuloConPedido(ArticuloEtiqueta articulo, String pedido) {
    }

    /**
     * Los artículos de la caja con su número de pedido, en el orden del
     * packing list. Un artículo es referencia + color + destinación hija
     * + PEDIDO: el mismo modelo con dos pedidos distintos en la caja son dos
     * artículos, cada uno con sus unidades, porque juntarlos dejaba en la
     * etiqueta solo el primer pedido.
     *
     * Una línea sin pedido no abre un artículo aparte si otra línea del
     * mismo modelo y destinación sí lo trae: se junta con la primera de esas,
     * como se hacía antes. Solo si ninguna lo trae el artículo sale sin
     * pedido, y entonces deja "NOT FOUND" en SU posición, no un hueco: la
     * etiqueta se lee en paralelo y un hueco haría dudar de a qué referencia
     * le falta el pedido.
     */
    private static List<ArticuloConPedido> articulosConPedido(CajaFisica caja) {
        Map<String, String> primerPedido = new LinkedHashMap<>();
        for (CajaData linea : caja.lineas()) {
            if (tienePedido(linea)) {
                primerPedido.putIfAbsent(claveModelo(linea), linea.getNumeroPedido());
            }
        }
        Map<String, ArticuloConPedido> porClave = new LinkedHashMap<>();
        for (CajaData linea : caja.lineas()) {
            String pedido = tienePedido(linea)
                    ? linea.getNumeroPedido()
                    : primerPedido.get(claveModelo(linea));
            porClave.merge(claveModelo(linea) + "|" + pedido,
                    new ArticuloConPedido(new ArticuloEtiqueta(linea.getReferencia(),
                            linea.getCodigoColor(), null, linea.getCantidad(),
                            linea.getCanal()), pedido),
                    (previo, nuevo) -> new ArticuloConPedido(new ArticuloEtiqueta(
                            previo.articulo().referencia(), previo.articulo().codigoColor(),
                            null, previo.articulo().cantidad() + nuevo.articulo().cantidad(),
                            previo.articulo().canal()), previo.pedido()));
        }
        return List.copyOf(porClave.values());
    }

    private static boolean tienePedido(CajaData linea) {
        return linea.getNumeroPedido() != null && !linea.getNumeroPedido().isBlank();
    }

    /** Referencia + color + destinación hija: el modelo, sin contar el pedido. */
    private static String claveModelo(CajaData linea) {
        return linea.getReferencia() + "|" + linea.getCodigoColor() + "|" + linea.getCanal();
    }

    private static String oNoDisponible(String valor) {
        return (valor == null || valor.isBlank()) ? NO_DISPONIBLE : valor;
    }

    /**
     * Peso del palet: la suma de los pesos de sus cajas FÍSICAS (uno por
     * caja, el de su línea líder) más la tara. En blanco, con aviso, si
     * alguna de esas cajas no trae peso.
     *
     * Una destinación que se manda suelta (cajas con
     * {@link CajaData#SIN_PALET}) no lleva hoja de palets ni aviso: no hay
     * ningún palet que etiquetar, así que no falta nada.
     *
     * Sin ninguna etiqueta que escribir el excel sale SIN la hoja de palets,
     * como en AMI: antes se conservaba con la etiqueta modelo de la plantilla
     * en blanco, y una etiqueta de palet sin rango de cajas ni peso se
     * imprime y se pega en un bulto igual que una buena.
     */
    private List<EtiquetaPaletApc> etiquetasDePalet(List<CajaFisica> cajasFisicas,
                                                    DestinoData destino,
                                                    List<PaletData> palets,
                                                    List<AvisoEtiqueta> avisos) {
        String nombreDestino = destino.getNombreDestino();
        if (seMandaSuelta(destino)) {
            return List.of();
        }
        // El palet 0 no es un palet: es la marca de las cajas que van
        // sueltas. Etiquetarlo pegaría en un bulto la etiqueta de un palet
        // que no existe.
        List<PaletData> deVerdad = palets.stream()
                .filter(palet -> palet.getNumeroPalet() != CajaData.SIN_PALET)
                .sorted(Comparator.comparingInt(PaletData::getNumeroPalet))
                .toList();
        if (deVerdad.isEmpty()) {
            avisos.add(AvisoEtiqueta.deDestino(nombreDestino,
                    "sin palets", "El excel sale sin hoja de etiquetas de palet"));
            return List.of();
        }
        List<EtiquetaPaletApc> etiquetas = new ArrayList<>();
        for (PaletData palet : deVerdad) {
            // Las cajas del palet se cuentan de LAS CAJAS y no del rango
            // cajaInicio..cajaFin del PaletData: ese es el del envío original
            // y se queda viejo en cuanto se corrige un palet en la revisión.
            List<CajaFisica> suyas = cajasFisicas.stream()
                    .filter(caja -> Integer.valueOf(palet.getNumeroPalet())
                            .equals(caja.numeroPalet()))
                    .toList();
            if (suyas.isEmpty()) {
                avisos.add(AvisoEtiqueta.dePalet(nombreDestino, palet.getNumeroPalet(),
                        "sin cajas asignadas", "No se le genera etiqueta"));
                continue;
            }
            int numeroCajas = suyas.size();
            Double peso = null;
            boolean completo = true;
            for (CajaFisica caja : suyas) {
                if (caja.pesoBrutoKg() == null) {
                    completo = false;
                } else {
                    peso = (peso == null ? 0 : peso) + caja.pesoBrutoKg();
                }
            }
            if (!completo || peso == null) {
                avisos.add(AvisoEtiqueta.dePalet(nombreDestino, palet.getNumeroPalet(),
                        "con cajas sin peso", "Etiqueta de palet sin peso"));
                peso = null;
            } else {
                peso += palet.taraOPorDefecto();
            }
            etiquetas.add(new EtiquetaPaletApc(palet.getNumeroPalet(), numeroCajas, kg(peso),
                    destinosSiVarios(suyas, nombreDestino)));
        }
        return etiquetas;
    }

    /**
     * Envío suelto: TODAS las cajas de la destinación llevan
     * {@link CajaData#SIN_PALET}. Basta con que una lleve palet de verdad
     * para que la hoja de palets vuelva a hacer falta y su ausencia sea un
     * aviso.
     */
    private static boolean seMandaSuelta(DestinoData destino) {
        return !destino.getCajas().isEmpty() && destino.getCajas().stream()
                .allMatch(caja -> Integer.valueOf(CajaData.SIN_PALET)
                        .equals(caja.getNumeroPalet()));
    }

    private static String kg(Double peso) {
        return peso == null ? null : String.format(ESPANOL, "%.2f Kg", peso);
    }

    private static String claveRefColor(CajaData caja) {
        return caja.getReferencia() + "|" + caja.getCodigoColor();
    }

    private static int tallaNumerica(CajaData caja) {
        try {
            return Integer.parseInt(caja.getTalla().trim());
        } catch (RuntimeException e) {
            return Integer.MAX_VALUE; // tallas raras al final, sin romper
        }
    }
}
