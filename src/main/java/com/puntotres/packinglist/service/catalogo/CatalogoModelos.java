package com.puntotres.packinglist.service.catalogo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.puntotres.packinglist.model.EtiquetaInterior;
import com.puntotres.packinglist.persistence.Articulo;
import com.puntotres.packinglist.persistence.ArticuloColor;
import com.puntotres.packinglist.persistence.ArticuloColorId;
import com.puntotres.packinglist.persistence.ArticuloColorRepository;
import com.puntotres.packinglist.persistence.ArticuloId;
import com.puntotres.packinglist.persistence.ArticuloRepository;
import com.puntotres.packinglist.persistence.FotoCatalogo;
import com.puntotres.packinglist.persistence.FotoCatalogoRepository;
import com.puntotres.packinglist.persistence.Incorporacion;
import com.puntotres.packinglist.persistence.Modelo;
import com.puntotres.packinglist.persistence.ModeloRepository;
import com.puntotres.packinglist.persistence.ModeloTemporada;
import com.puntotres.packinglist.persistence.ModeloTemporadaId;
import com.puntotres.packinglist.persistence.ModeloTemporadaRepository;
import com.puntotres.packinglist.persistence.Piel;
import com.puntotres.packinglist.persistence.PielId;
import com.puntotres.packinglist.persistence.PielRepository;
import com.puntotres.packinglist.persistence.TablaColores;
import com.puntotres.packinglist.persistence.TemporadaGuardada;
import com.puntotres.packinglist.persistence.TipoArticulo;
import com.puntotres.packinglist.service.corte.ProduccionCorte;
import com.puntotres.packinglist.service.corte.ArticuloCorte;
import com.puntotres.packinglist.service.corte.ClienteCorte;
import com.puntotres.packinglist.service.corte.ColorCorte;
import com.puntotres.packinglist.service.corte.DocumentosCorteService;
import com.puntotres.packinglist.service.corte.PedidoCorte;
import com.puntotres.packinglist.service.corte.ProduccionPuntotresExcel;
import com.puntotres.packinglist.service.corte.ReferenciaCorte;

/**
 * El catálogo de modelos: lo que el programa sabe de cada modelo de cada
 * cliente, en dos niveles. El MODELO es la forma del bolso ("ULL027"); el
 * ARTÍCULO es el modelo en una piel ("ULL027.AL0103"), que es la referencia
 * que escribe el cliente. Las memorias del taller y del corte
 * ({@code MemoriaReferencias}, {@code MemoriaPieles}) son fachadas sobre
 * estas tablas.
 *
 * Cómo se parte una referencia en modelo y piel lo dice la regla de cada
 * cliente ({@code ClienteCorte.partir}, vía {@link DocumentosCorteService}):
 * AMI por el punto, APC por el guion, un genérico no la parte. No se
 * normaliza nada más: "AL245" y "AL0245" son dos pieles (decisión del
 * usuario; el día que el excel de producción se genere desde el de pedido el
 * duplicado desaparece solo). Una referencia que la regla no sabe partir se
 * guarda tal cual, con modelo = la referencia y sin piel, y queda fuera de la
 * herencia y la propagación: no se sabe de qué modelo es de verdad.
 *
 * Herencia y propagación entre las pieles de un modelo: un artículo nuevo
 * arranca con el cartón, las unidades, el forro y las combinaciones que
 * TODOS sus hermanos con dato comparten (el peso no: cambia con la piel); y
 * al cambiar uno de esos campos desde la pantalla, el cambio se copia a los
 * hermanos que decían lo mismo o estaban vacíos y respeta a los que no. Es
 * la regla que ya usaba el nombre de piel en la tabla del corte. El taller
 * NO propaga: {@code MemoriaReferencias.recordar} escribe solo su artículo.
 *
 * El modelo tiene un id interno y los artículos, fotos y temporadas cuelgan
 * de él, porque un prototipo puede no tener código todavía. La API por
 * (cliente, código) se conserva, resolviendo el id con el código; las
 * versiones por id son para lo que también tiene que ver a los prototipos.
 * El alta automática ({@link #incorporar}) nunca cambia la etapa de un
 * modelo que ya existía, y uno que crea nace en PRODUCCION.
 */
@Service
public class CatalogoModelos {

    public static final int MAXIMO_COMBINACIONES = 4;

    /** Los campos del artículo que se editan celda a celda. */
    public enum CampoArticulo {
        MEDIDA_CAJA, UNIDADES_POR_CAJA, BOLSA_TELA, ETIQUETA_INTERIOR, PESO_NETO_UNIDAD_KG, FORRO, COMBINACION1, COMBINACION2, COMBINACION3, COMBINACION4;

        /** Lo que cabe en la bolsa de tela (decisión del usuario). */
        public static final int LARGO_BOLSA_TELA = 12;

        /** El peso es de la piel y no se copia a las hermanas. */
        public boolean sePropaga() {
            return this != PESO_NETO_UNIDAD_KG;
        }

        /** Lo que vale ahora en el artículo, como texto: lo que la pantalla enseña y lo que se compara al propagar. */
        String leer(Articulo articulo) {
            return switch (this) {
                case MEDIDA_CAJA -> articulo.getMedidaCaja();
                case UNIDADES_POR_CAJA -> articulo.getUnidadesPorCaja() == null ? ""
                        : String.valueOf(articulo.getUnidadesPorCaja());
                case PESO_NETO_UNIDAD_KG -> articulo.getPesoNetoUnidadKg() == null ? "" : String.valueOf(articulo.getPesoNetoUnidadKg());
                case BOLSA_TELA -> articulo.getBolsaTela();
                case ETIQUETA_INTERIOR -> articulo.getEtiquetaInterior();
                case FORRO -> articulo.getForro();
                case COMBINACION1, COMBINACION2, COMBINACION3, COMBINACION4 ->
                        articulo.getCasillasCombinacion().get(indiceCombinacion());
            };
        }

        /** Escribe el valor ya validado; vacío borra el campo. */
        void escribir(Articulo articulo, String valor) {
            switch (this) {
                case MEDIDA_CAJA -> articulo.setMedidaCaja(valor);
                case UNIDADES_POR_CAJA -> articulo.setUnidadesPorCaja(valor.isEmpty() ? null : Integer.valueOf(valor));
                case PESO_NETO_UNIDAD_KG -> articulo.setPesoNetoUnidadKg(valor.isEmpty() ? null : Double.valueOf(valor));
                case BOLSA_TELA -> articulo.setBolsaTela(valor);
                case ETIQUETA_INTERIOR -> articulo.setEtiquetaInterior(valor);
                case FORRO -> articulo.setForro(valor);
                case COMBINACION1, COMBINACION2, COMBINACION3, COMBINACION4 ->
                        articulo.setCombinacion(indiceCombinacion(), valor);
            }
        }

        private int indiceCombinacion() {
            return ordinal() - COMBINACION1.ordinal();
        }

        /**
         * Normaliza y valida lo tecleado. Los textos van en mayúsculas y sin
         * espacios de sobra, para que "badana" y "BADANA" sean lo mismo; los
         * números tienen que serlo y ser positivos.
         */
        String validar(String valor) {
            String limpio = valor == null ? "" : valor.trim();
            if (limpio.isEmpty()) {
                return "";
            }
            return switch (this) {
                case UNIDADES_POR_CAJA -> {
                    try {
                        int unidades = Integer.parseInt(limpio);
                        if (unidades <= 0) {
                            throw new NumberFormatException();
                        }
                        yield String.valueOf(unidades);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException(
                                "Las unidades por caja son un número entero mayor que cero");
                    }
                }
                case PESO_NETO_UNIDAD_KG -> {
                    try {
                        double peso = Double.parseDouble(limpio.replace(',', '.'));
                        if (!(peso > 0)) {
                            throw new NumberFormatException();
                        }
                        yield String.valueOf(peso);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("El peso es un número de kilos mayor que cero");
                    }
                }
                case MEDIDA_CAJA -> limpio.toLowerCase(Locale.ROOT);
                case BOLSA_TELA -> {
                    if (limpio.length() > LARGO_BOLSA_TELA) {
                        throw new IllegalArgumentException(
                                "La bolsa de tela tiene como mucho " + LARGO_BOLSA_TELA + " letras");
                    }
                    yield limpio.toUpperCase(Locale.ROOT);
                }
                case ETIQUETA_INTERIOR -> EtiquetaInterior.opcion(limpio).orElseThrow(
                        () -> new IllegalArgumentException("La etiqueta interior es una de: "
                                + String.join(", ", EtiquetaInterior.OPCIONES)));
                default -> limpio.toUpperCase(Locale.ROOT);
            };
        }
    }

    /** Los campos del modelo que se editan celda a celda. */
    public enum CampoModelo { NOMBRE, TIPO }

    /** Una referencia tocada por la propagación y lo que decía antes, para poder deshacer. */
    public record Propagada(String referencia, String anterior) {
    }

    public record Propagacion(List<Propagada> propagadas) {

        public Propagacion {
            propagadas = List.copyOf(propagadas);
        }
    }

    /**
     * Lo que ha pasado al meter un excel de temporada en el catálogo: para el
     * aviso emergente. {@code pielesNombradas}: pieles que no tenían nombre y
     * lo han cogido del excel (solo el de producción lo trae).
     */
    public record ResumenAlta(int articulos, int articulosNuevos, int modelosNuevos, int colores,
                              int coloresNuevos, int pielesNombradas, List<String> avisos) {

        /** Lo que da una temporada sin ese excel. */
        public static final ResumenAlta NADA = new ResumenAlta(0, 0, 0, 0, 0, 0, List.of());

        public ResumenAlta {
            avisos = List.copyOf(avisos);
        }

        public ResumenAlta conPielesNombradas(int nombradas) {
            return new ResumenAlta(articulos, articulosNuevos, modelosNuevos, colores, coloresNuevos, nombradas,
                    avisos);
        }
    }

    private final ModeloRepository modelos;
    private final ArticuloRepository articulos;
    private final PielRepository pieles;
    private final ArticuloColorRepository coloresDeArticulo;
    private final ModeloTemporadaRepository temporadasDeModelo;
    private final FotoCatalogoRepository fotosDeModelo;
    private final TablaColores tablaColores;
    private final DocumentosCorteService reglas;
    private final HistorialDelTaller historial;

    public CatalogoModelos(ModeloRepository modelos, ArticuloRepository articulos, PielRepository pieles,
                           ArticuloColorRepository coloresDeArticulo, ModeloTemporadaRepository temporadasDeModelo,
                           FotoCatalogoRepository fotosDeModelo, TablaColores tablaColores,
                           DocumentosCorteService reglas, ObjectProvider<HistorialDelTaller> historial) {
        this.modelos = modelos;
        this.articulos = articulos;
        this.pieles = pieles;
        this.coloresDeArticulo = coloresDeArticulo;
        this.temporadasDeModelo = temporadasDeModelo;
        this.fotosDeModelo = fotosDeModelo;
        this.tablaColores = tablaColores;
        this.reglas = reglas;
        // Sin la app del taller en el contexto, ningún modelo tiene historial.
        this.historial = historial.getIfAvailable(() -> modeloId -> false);
    }

    // --- Alta automática desde el excel de una temporada ---

    /**
     * Lee el excel de PEDIDO del cliente que guarda la temporada (entero,
     * cinturones incluidos) y mete lo que trae en el catálogo. Sin excel de
     * pedido no hace nada. Lanza IllegalArgumentException o IOException si el
     * excel no se deja leer; quien llama decide qué hacer (la pantalla guarda
     * la temporada y avisa).
     */
    @Transactional
    public ResumenAlta incorporarPedido(TemporadaGuardada temporada) throws IOException {
        if (!temporada.tienePedido()) {
            return ResumenAlta.NADA;
        }
        String cliente = temporada.getCliente();
        ClienteCorte lector = reglas.clientePara(cliente).orElseThrow(() -> new IllegalArgumentException(
                "El pedido de " + cliente + " todavía no se sabe leer"));
        return incorporar(cliente, lector.pedidoEntero(temporada.getExcelPedido()), temporada.getId());
    }

    /**
     * Lee el excel de PRODUCCIÓN de Puntotres que guarda la temporada y mete
     * lo que trae en el catálogo, como {@link #incorporarPedido}. Además pone
     * nombre a las pieles que no lo tienen, con lo escrito en la columna PIEL:
     * es el único sitio de donde sale, porque ningún pedido de cliente lo
     * trae. Solo rellena huecos: un nombre tecleado en /colores o en el corte
     * no se pisa.
     */
    @Transactional
    public ResumenAlta incorporarProduccion(TemporadaGuardada temporada) throws IOException {
        if (!temporada.tieneProduccion()) {
            return ResumenAlta.NADA;
        }
        String cliente = clave(temporada.getCliente());
        ProduccionCorte produccion = ProduccionPuntotresExcel.leer(temporada.getExcelProduccion(),
                reglas.reglasDeProduccion(cliente));
        ResumenAlta alta = incorporar(cliente, produccion.pedido(), temporada.getId());
        int nombradas = 0;
        for (Map.Entry<String, String> deLaReferencia : produccion.pielDe().entrySet()) {
            String nombre = deLaReferencia.getValue() == null ? ""
                    : deLaReferencia.getValue().trim().toUpperCase(Locale.ROOT);
            Articulo articulo = articulos.findById(new ArticuloId(cliente, clave(deLaReferencia.getKey())))
                    .orElse(null);
            if (nombre.isEmpty() || articulo == null || !articulo.tienePiel()) {
                continue;
            }
            Piel piel = pieles.findById(new PielId(cliente, articulo.getRefPiel())).orElse(null);
            if (piel != null && piel.getNombre().isEmpty()) {
                piel.actualizar(nombre);
                nombradas++;
            }
        }
        return alta.conPielesNombradas(nombradas);
    }

    /**
     * Mete un pedido (visto desde el corte: una entrada por referencia con
     * sus colores) en el catálogo: pieles, modelos y artículos que falten,
     * el código de cada color en la tabla de colores del cliente, el
     * artículo en cada color, y el vínculo de cada modelo con la temporada.
     * Lo que ya existía NO se toca: solo se rellenan huecos (el nombre de un
     * modelo, la descripción de un color).
     *
     * Un color sin código (el bicolor de AMI, los de un genérico) entra en el
     * artículo por su descripción entera y no toca la tabla de colores: esa
     * tabla es de códigos.
     */
    @Transactional
    public ResumenAlta incorporar(String cliente, PedidoCorte pedido, Long temporadaId) {
        String elCliente = clave(cliente);
        int articulosNuevos = 0;
        int modelosNuevos = 0;
        Set<String> coloresVistos = new LinkedHashSet<>();
        Map<String, String> codigosDeColor = new LinkedHashMap<>();
        Set<Long> modelosDelPedido = new LinkedHashSet<>();
        for (ArticuloCorte entrada : pedido.articulos()) {
            String referencia = clave(entrada.referencia().referencia());
            if (referencia.isEmpty()) {
                continue;
            }
            boolean habiaArticulo = articulos.existsById(new ArticuloId(elCliente, referencia));
            // El modelo se mira ANTES de asegurar el artículo, que ya lo crea.
            ReferenciaCorte partida = reglas.reglasDeProduccion(elCliente).partir(referencia);
            String codigoModelo = partida.tienePiel() ? partida.modelo() : referencia;
            boolean habiaModelo = modelos.findByClienteAndCodigo(elCliente, codigoModelo).isPresent();
            Articulo articulo = asegurarArticulo(elCliente, referencia);
            if (!habiaArticulo) {
                articulosNuevos++;
            }
            // El modelo del artículo, ya exista o lo acabe de crear asegurarArticulo
            // (nace en PRODUCCION). Solo se le rellena el nombre: la etapa de un
            // modelo que ya existía la cambia una persona, no un pedido.
            Modelo modelo = modelos.findById(articulo.getModeloId()).orElseThrow();
            rellenarNombre(modelo, entrada.nombreModelo());
            if (!habiaModelo) {
                modelosNuevos++;
            }
            modelosDelPedido.add(modelo.getId());
            for (ColorCorte color : entrada.colores()) {
                String codigo = clave(color.codigo());
                String descripcion = color.descripcion() == null ? "" : color.descripcion().trim();
                String claveColor = codigo.isEmpty() ? descripcion.toUpperCase(Locale.ROOT) : codigo;
                if (claveColor.isEmpty()) {
                    continue;
                }
                if (!codigo.isEmpty()) {
                    codigosDeColor.merge(codigo, descripcion, (antes, nueva) -> antes.isEmpty() ? nueva : antes);
                }
                coloresVistos.add(claveColor);
                ArticuloColorId id = new ArticuloColorId(elCliente, referencia, claveColor);
                if (!coloresDeArticulo.existsById(id)) {
                    // La piel principal arranca con el color del bolso, como en la tabla del corte.
                    coloresDeArticulo.save(new ArticuloColor(elCliente, referencia, claveColor,
                            descripcion.toUpperCase(Locale.ROOT), "", List.of()));
                }
            }
        }
        Incorporacion enLaTabla = tablaColores.incorporar(elCliente, codigosDeColor);
        if (temporadaId != null) {
            for (Long modeloId : modelosDelPedido) {
                vincularTemporada(modeloId, temporadaId);
            }
        }
        return new ResumenAlta(pedido.articulos().size(), articulosNuevos, modelosNuevos, coloresVistos.size(),
                enLaTabla.anadidos().size(), 0, pedido.avisos());
    }

    // --- Los colores de un artículo (la piel, el forro y las combinaciones en cada color del bolso) ---

    /** Los campos del color de un artículo que se editan celda a celda. */
    public enum CampoColor {
        COLOR_PIEL, COLOR_FORRO, COLOR_COMBINACION1, COLOR_COMBINACION2, COLOR_COMBINACION3, COLOR_COMBINACION4
    }

    public List<ArticuloColor> coloresDe(String cliente, String referencia) {
        if (vacio(cliente) || vacio(referencia)) {
            return List.of();
        }
        return coloresDeArticulo.findByClienteAndReferenciaOrderByCodigoColor(clave(cliente), clave(referencia));
    }

    /** El artículo en ese color del bolso, creándolo vacío (y el artículo) si falta. */
    @Transactional
    public ArticuloColor asegurarColor(String cliente, String referencia, String codigoColor) {
        if (vacio(codigoColor)) {
            throw new IllegalArgumentException("El color necesita su código, o su descripción si no tiene");
        }
        Articulo articulo = asegurarArticulo(cliente, referencia);
        ArticuloColorId id = new ArticuloColorId(articulo.getCliente(), articulo.getReferencia(), clave(codigoColor));
        return coloresDeArticulo.findById(id).orElseGet(() -> coloresDeArticulo.save(
                new ArticuloColor(id.cliente(), id.referencia(), id.codigoColor(), "", "", List.of())));
    }

    /** Escribe un color de piel del artículo en ese color del bolso; vacío borra. En mayúsculas, como todo texto. */
    @Transactional
    public void guardarCampoColor(String cliente, String referencia, String codigoColor, CampoColor campo,
                                  String valor) {
        ArticuloColor color = asegurarColor(cliente, referencia, codigoColor);
        String limpio = valor == null ? "" : valor.trim().toUpperCase(Locale.ROOT);
        List<String> combinaciones = new ArrayList<>(color.getColoresCombinacion());
        while (combinaciones.size() < MAXIMO_COMBINACIONES) {
            combinaciones.add("");
        }
        String piel = color.getColorPiel();
        String forro = color.getColorForro();
        switch (campo) {
            case COLOR_PIEL -> piel = limpio;
            case COLOR_FORRO -> forro = limpio;
            default -> combinaciones.set(campo.ordinal() - CampoColor.COLOR_COMBINACION1.ordinal(), limpio);
        }
        color.actualizar(piel, forro, combinaciones);
    }

    /** Los forros, las combinaciones y las bolsas de tela distintos ya guardados de un cliente, para autocompletar. */
    public record TextosConocidos(List<String> forros, List<String> combinaciones, List<String> bolsas) {
    }

    public TextosConocidos textosConocidos(String cliente) {
        Set<String> forros = new java.util.TreeSet<>();
        Set<String> combinaciones = new java.util.TreeSet<>();
        Set<String> bolsas = new java.util.TreeSet<>();
        for (Articulo articulo : articulosDe(cliente)) {
            if (!articulo.getForro().isEmpty()) {
                forros.add(articulo.getForro());
            }
            combinaciones.addAll(articulo.getCombinaciones());
            if (!articulo.getBolsaTela().isEmpty()) {
                bolsas.add(articulo.getBolsaTela());
            }
        }
        return new TextosConocidos(List.copyOf(forros), List.copyOf(combinaciones), List.copyOf(bolsas));
    }

    /** Apunta que el modelo va en esa temporada; si ya lo estaba, no hace nada. */
    @Transactional
    public void vincularTemporada(Long modeloId, Long temporadaId) {
        if (modeloId == null || temporadaId == null) {
            return;
        }
        ModeloTemporadaId id = new ModeloTemporadaId(modeloId, temporadaId);
        if (!temporadasDeModelo.existsById(id)) {
            temporadasDeModelo.save(new ModeloTemporada(modeloId, temporadaId));
        }
    }

    /** Quita el modelo de esa temporada: el modelo y la temporada se quedan, el vínculo no. */
    @Transactional
    public void quitarTemporada(Long modeloId, Long temporadaId) {
        if (modeloId != null && temporadaId != null) {
            temporadasDeModelo.deleteById(new ModeloTemporadaId(modeloId, temporadaId));
        }
    }

    /** Suelta los modelos de una temporada (al cambiarla de cliente): los modelos se quedan, el vínculo no. */
    @Transactional
    public void desvincularTemporada(Long temporadaId) {
        if (temporadaId != null) {
            temporadasDeModelo.deleteByTemporadaId(temporadaId);
        }
    }

    /**
     * Los códigos de modelo que fueron en una temporada, en orden. Un
     * prototipo sin código no sale: aquí solo hay códigos.
     */
    public Set<String> codigosDeModeloEn(String cliente, Long temporadaId) {
        Set<String> codigos = new LinkedHashSet<>();
        for (Modelo modelo : modelosEn(cliente, temporadaId)) {
            if (modelo.getCodigo() != null) {
                codigos.add(modelo.getCodigo());
            }
        }
        return codigos;
    }

    /** Los ids de los modelos que fueron en una temporada, prototipos sin código incluidos. */
    public Set<Long> idsDeModeloEn(String cliente, Long temporadaId) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Modelo modelo : modelosEn(cliente, temporadaId)) {
            ids.add(modelo.getId());
        }
        return ids;
    }

    /** Los modelos del cliente que fueron en una temporada, en el orden de sus vínculos. */
    private List<Modelo> modelosEn(String cliente, Long temporadaId) {
        if (vacio(cliente) || temporadaId == null) {
            return List.of();
        }
        String elCliente = clave(cliente);
        List<Long> ids = temporadasDeModelo.findByTemporadaId(temporadaId).stream()
                .map(ModeloTemporada::getModeloId)
                .toList();
        Map<Long, Modelo> porId = new LinkedHashMap<>();
        modelos.findAllById(ids).forEach(modelo -> porId.put(modelo.getId(), modelo));
        return ids.stream()
                .map(porId::get)
                .filter(modelo -> modelo != null && elCliente.equals(modelo.getCliente()))
                .toList();
    }

    /**
     * Los ids de los modelos que solo van en temporadas inactivas (alguna, y
     * ninguna activa), de todos los clientes. El catálogo y la app de modelos
     * no los enseñan salvo que se pida (decisión del usuario, diciembre de
     * 2026); uno sin temporada sí se enseña.
     */
    public Set<Long> idsSoloEnTemporadasInactivas() {
        return temporadasDeModelo.idsSoloEnTemporadasInactivas();
    }

    /** Los ids de las temporadas en que ha ido un modelo. */
    public List<Long> temporadasDe(String cliente, String codigoModelo) {
        return modelo(cliente, codigoModelo).map(modelo -> temporadasDeModelo(modelo.getId())).orElse(List.of());
    }

    /** Los ids de las temporadas en que ha ido un modelo, por su id. */
    public List<Long> temporadasDeModelo(Long modeloId) {
        if (modeloId == null) {
            return List.of();
        }
        return temporadasDeModelo.findByModeloId(modeloId).stream()
                .map(ModeloTemporada::getTemporadaId)
                .toList();
    }

    public Optional<Modelo> modelo(String cliente, String codigo) {
        if (vacio(cliente) || vacio(codigo)) {
            return Optional.empty();
        }
        return modelos.findByClienteAndCodigo(clave(cliente), clave(codigo));
    }

    public Optional<Modelo> modelo(Long id) {
        return id == null ? Optional.empty() : modelos.findById(id);
    }

    public Optional<Articulo> articulo(String cliente, String referencia) {
        if (vacio(cliente) || vacio(referencia)) {
            return Optional.empty();
        }
        return articulos.findById(new ArticuloId(clave(cliente), clave(referencia)));
    }

    public List<Modelo> modelosDe(String cliente) {
        return vacio(cliente) ? List.of() : modelos.findByClienteOrderByCodigoAscNombrePrototipoAsc(clave(cliente));
    }

    public List<Articulo> articulosDe(String cliente) {
        return vacio(cliente) ? List.of() : articulos.findByClienteOrderByReferencia(clave(cliente));
    }

    /** Todos los artículos de un modelo (con piel o sin ella), por referencia. */
    public List<Articulo> articulosDelModelo(Long modeloId) {
        return modeloId == null ? List.of() : articulos.findByModeloIdOrderByReferencia(modeloId);
    }

    /** Los artículos del modelo que tienen piel, por referencia: los que heredan y propagan entre sí. */
    public List<Articulo> hermanos(String cliente, String codigoModelo) {
        return modelo(cliente, codigoModelo).map(modelo -> hermanos(modelo.getId())).orElse(List.of());
    }

    private List<Articulo> hermanos(Long modeloId) {
        return articulosDelModelo(modeloId).stream()
                .filter(Articulo::tienePiel)
                .toList();
    }

    /**
     * Devuelve el modelo, creándolo si falta (nace en PRODUCCION). Un nombre
     * que llega solo rellena el hueco: lo tecleado no se pisa.
     */
    @Transactional
    public Modelo asegurarModelo(String cliente, String codigo, String nombre) {
        return asegurarModelo(clave(cliente), clave(codigo), nombre, TipoArticulo.porReferencia(codigo));
    }

    private Modelo asegurarModelo(String elCliente, String elCodigo, String nombre, TipoArticulo tipo) {
        String elNombre = nombre == null ? "" : nombre.trim();
        Modelo modelo = modelos.findByClienteAndCodigo(elCliente, elCodigo).orElse(null);
        if (modelo == null) {
            return modelos.save(new Modelo(elCliente, elCodigo, elNombre.isEmpty() ? null : elNombre, tipo));
        }
        rellenarNombre(modelo, elNombre);
        return modelo;
    }

    /** El nombre del bolso que llega solo rellena el hueco. Ni el nombre tecleado ni la etapa se tocan. */
    private static void rellenarNombre(Modelo modelo, String nombre) {
        String elNombre = nombre == null ? "" : nombre.trim();
        if (modelo.getNombre().isEmpty() && !elNombre.isEmpty()) {
            modelo.setNombre(elNombre);
        }
    }

    /**
     * Devuelve el artículo, creando la piel, el modelo y el artículo si
     * faltan. El artículo nuevo hereda de sus hermanos lo que todos
     * comparten; uno sin piel no hereda nada.
     */
    @Transactional
    public Articulo asegurarArticulo(String cliente, String referencia) {
        if (vacio(cliente) || vacio(referencia)) {
            throw new IllegalArgumentException("El artículo necesita cliente y referencia");
        }
        String elCliente = clave(cliente);
        String laReferencia = clave(referencia);
        Articulo existente = articulos.findById(new ArticuloId(elCliente, laReferencia)).orElse(null);
        if (existente != null) {
            return existente;
        }
        ReferenciaCorte partida = reglas.reglasDeProduccion(elCliente).partir(laReferencia);
        String refPiel = partida.tienePiel() ? partida.piel() : null;
        String codigoModelo = partida.tienePiel() ? partida.modelo() : laReferencia;
        if (refPiel != null && pieles.findById(new PielId(elCliente, refPiel)).isEmpty()) {
            pieles.save(new Piel(elCliente, refPiel, ""));
        }
        Modelo modelo = asegurarModelo(elCliente, codigoModelo, "", TipoArticulo.porReferencia(laReferencia));
        Articulo nuevo = new Articulo(elCliente, laReferencia, modelo.getId(), refPiel);
        if (refPiel != null) {
            heredar(nuevo, hermanos(modelo.getId()));
        }
        return articulos.save(nuevo);
    }

    /** Copia a {@code nuevo} cada campo heredable en el que todos los hermanos con dato dicen lo mismo. */
    private static void heredar(Articulo nuevo, List<Articulo> hermanos) {
        if (hermanos.isEmpty()) {
            return;
        }
        for (CampoArticulo campo : CampoArticulo.values()) {
            if (!campo.sePropaga()) {
                continue;
            }
            String comun = valorComun(hermanos, campo::leer);
            if (comun != null) {
                campo.escribir(nuevo, comun);
            }
        }
    }

    /** El valor que todos los que lo tienen comparten, o null si ninguno lo tiene o no coinciden. */
    private static String valorComun(List<Articulo> hermanos, Function<Articulo, String> leer) {
        String comun = null;
        for (Articulo hermano : hermanos) {
            String valor = leer.apply(hermano);
            if (valor.isEmpty()) {
                continue;
            }
            if (comun == null) {
                comun = valor;
            } else if (!comun.equals(valor)) {
                return null;
            }
        }
        return comun;
    }

    /**
     * Escribe el campo en el artículo (creándolo si falta) y, con
     * {@code propagar}, lo copia a los hermanos con piel que tenían el mismo
     * valor antiguo o estaban vacíos. Vacío borra el campo. Lanza
     * IllegalArgumentException con un mensaje en español si el valor no vale.
     */
    @Transactional
    public Propagacion guardarCampo(String cliente, String referencia, CampoArticulo campo, String valor,
                                    boolean propagar) {
        String validado = campo.validar(valor);
        Articulo articulo = asegurarArticulo(cliente, referencia);
        String anterior = campo.leer(articulo);
        campo.escribir(articulo, validado);
        List<Propagada> propagadas = new ArrayList<>();
        if (propagar && campo.sePropaga() && articulo.tienePiel()) {
            for (Articulo hermano : hermanos(articulo.getModeloId())) {
                if (hermano.getReferencia().equals(articulo.getReferencia())) {
                    continue;
                }
                String suyo = campo.leer(hermano);
                if (suyo.isEmpty() || suyo.equals(anterior)) {
                    campo.escribir(hermano, validado);
                    propagadas.add(new Propagada(hermano.getReferencia(), suyo));
                    compactarCombinaciones(hermano);
                }
            }
        }
        compactarCombinaciones(articulo);
        return new Propagacion(propagadas);
    }

    /**
     * Quita los huecos de las combinaciones de un artículo y corre con ellas
     * los colores de combinación de todos sus colores del bolso. El corte lee
     * las combinaciones compactadas y las empareja con sus colores por
     * posición: un hueco dejado desde la pantalla pondría a cada combinación
     * el color de otra.
     */
    private void compactarCombinaciones(Articulo articulo) {
        List<String> casillas = articulo.getCasillasCombinacion();
        List<Integer> conNombre = new ArrayList<>();
        for (int i = 0; i < casillas.size(); i++) {
            if (!casillas.get(i).isEmpty()) {
                conNombre.add(i);
            }
        }
        boolean yaCompactas = conNombre.size() == casillas.size()
                || conNombre.isEmpty() && casillas.stream().allMatch(String::isEmpty)
                || conNombre.get(conNombre.size() - 1) == conNombre.size() - 1;
        if (yaCompactas) {
            return;
        }
        articulo.setCombinaciones(conNombre.stream().map(casillas::get).toList());
        for (ArticuloColor color : coloresDeArticulo.findByClienteAndReferenciaOrderByCodigoColor(
                articulo.getCliente(), articulo.getReferencia())) {
            List<String> colores = new ArrayList<>(color.getColoresCombinacion());
            while (colores.size() < MAXIMO_COMBINACIONES) {
                colores.add("");
            }
            color.actualizar(color.getColorPiel(), color.getColorForro(),
                    conNombre.stream().map(colores::get).toList());
        }
    }

    @Transactional
    public void guardarCampoModelo(String cliente, String codigo, CampoModelo campo, String valor) {
        Modelo modelo = modelo(cliente, codigo).orElseThrow(() -> new IllegalArgumentException(
                "No hay ningún modelo " + codigo + " de " + cliente));
        String limpio = valor == null ? "" : valor.trim();
        switch (campo) {
            case NOMBRE -> modelo.setNombre(limpio.isEmpty() ? null : limpio.toUpperCase(Locale.ROOT));
            case TIPO -> {
                try {
                    modelo.setTipo(TipoArticulo.valueOf(limpio.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("El tipo es BOLSO o CINTURON");
                }
            }
        }
    }

    /** El mensaje de no poder borrar un modelo con historial del taller. */
    public static final String NO_SE_BORRA_CON_HISTORIAL = "El modelo tiene modificaciones o documentos de la app "
            + "del taller y no se puede borrar; quítalo de la temporada o déjalo inactivo";

    /**
     * Borra el modelo; sus artículos, colores, fotos y temporadas caen con él
     * (FK del esquema). Un modelo con historial del taller (modificaciones o
     * documentos) NO se borra: esta pantalla no sabe nada del taller y un
     * clic aquí no debe llevarse avisos y órdenes que no se borran nunca.
     *
     * @throws IllegalStateException si el modelo tiene historial del taller
     */
    @Transactional
    public void borrarModelo(String cliente, String codigo) {
        Optional<Modelo> modelo = modelo(cliente, codigo);
        if (modelo.isEmpty()) {
            return;
        }
        if (historial.tieneHistorial(modelo.get().getId())) {
            throw new IllegalStateException(NO_SE_BORRA_CON_HISTORIAL);
        }
        modelos.delete(modelo.get());
    }

    /**
     * Pasa al modelo {@code aModeloId} todo lo del catálogo que cuelga de
     * {@code deModeloId}: sus artículos (con sus colores, que cuelgan del
     * artículo), sus fotos y sus temporadas. Es la parte del catálogo de
     * juntar dos modelos; borrar el que se queda vacío es de quien llama.
     *
     * Las fotos van detrás de las que ya tenía el destino, con un nombre libre
     * si chocan (una foto se identifica por su nombre dentro del modelo), y
     * la principal del origen solo sigue siéndolo si el destino no tenía
     * ninguna. Una temporada que ya tenía el destino no se duplica.
     */
    @Transactional
    public void moverHijos(Long deModeloId, Long aModeloId) {
        if (deModeloId == null || aModeloId == null || deModeloId.equals(aModeloId)) {
            return;
        }
        for (Articulo articulo : articulos.findByModeloIdOrderByReferencia(deModeloId)) {
            articulo.moverA(aModeloId);
        }
        List<FotoCatalogo> delDestino = fotosDeModelo.findByModeloIdOrderByOrdenAscIdAsc(aModeloId);
        int orden = delDestino.isEmpty() ? 0 : delDestino.get(delDestino.size() - 1).getOrden() + 1;
        boolean tienePrincipal = delDestino.stream().anyMatch(FotoCatalogo::isPrincipal);
        Set<String> usados = new HashSet<>();
        delDestino.forEach(foto -> usados.add(foto.getNombreFichero().toLowerCase(Locale.ROOT)));
        for (FotoCatalogo foto : fotosDeModelo.findByModeloIdOrderByOrdenAscIdAsc(deModeloId)) {
            String nombre = FotoCatalogo.nombreLibre(foto.getNombreFichero(), usados);
            usados.add(nombre.toLowerCase(Locale.ROOT));
            foto.moverA(aModeloId, nombre, orden++, !tienePrincipal && foto.isPrincipal());
        }
        for (ModeloTemporada vinculo : temporadasDeModelo.findByModeloId(deModeloId)) {
            vincularTemporada(aModeloId, vinculo.getTemporadaId());
            temporadasDeModelo.delete(vinculo);
        }
    }

    /** Lo que ha hecho {@link #quitarModelosDeTemporada}: para el mensaje de la pantalla. */
    /**
     * Lo que ha hecho {@link #quitarModelosDeTemporada}: para el mensaje de la
     * pantalla. {@code conHistorial} cuenta los desvinculados que solo iban en
     * esta temporada y se conservan por tener historial del taller.
     */
    public record ModelosQuitados(int borrados, int desvinculados, int conHistorial) {
    }

    /**
     * Quita del catálogo los modelos de una temporada. Un modelo que SOLO va
     * en esta temporada se borra entero (artículos, colores y fotos, por las
     * FK del esquema); uno que también va en otra se queda y solo pierde el
     * vínculo con esta, porque borrarlo vaciaría las otras temporadas sin
     * que nadie lo pidiera. Un modelo con historial del taller (modificaciones
     * o documentos) nunca se borra: solo pierde el vínculo, como si fuera en
     * otra temporada.
     */
    @Transactional
    public ModelosQuitados quitarModelosDeTemporada(String cliente, Long temporadaId) {
        int borrados = 0;
        int desvinculados = 0;
        int conHistorial = 0;
        for (Modelo modelo : modelosEn(cliente, temporadaId)) {
            boolean soloEnEsta = temporadasDeModelo(modelo.getId()).stream().allMatch(temporadaId::equals);
            boolean tieneHistorial = historial.tieneHistorial(modelo.getId());
            if (soloEnEsta && !tieneHistorial) {
                modelos.delete(modelo);
                borrados++;
            } else {
                temporadasDeModelo.deleteById(new ModeloTemporadaId(modelo.getId(), temporadaId));
                desvinculados++;
                if (tieneHistorial) {
                    conHistorial++;
                }
            }
        }
        return new ModelosQuitados(borrados, desvinculados, conHistorial);
    }

    /** Borra el artículo; sus colores caen con él (FK del esquema). El modelo se queda aunque sea el último. */
    @Transactional
    public void borrarArticulo(String cliente, String referencia) {
        articulo(cliente, referencia).ifPresent(articulos::delete);
    }

    /** Borra el artículo en ese color del bolso (su fila de colores); el artículo se queda. */
    @Transactional
    public void borrarColor(String cliente, String referencia, String codigoColor) {
        if (vacio(cliente) || vacio(referencia) || vacio(codigoColor)) {
            return;
        }
        coloresDeArticulo.deleteById(new ArticuloColorId(clave(cliente), clave(referencia), clave(codigoColor)));
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }

    /** Las claves se teclean o se leen de un excel: "ull027.al0103 " y "ULL027.AL0103" son el mismo artículo. */
    static String clave(String texto) {
        return Objects.requireNonNull(texto).trim().toUpperCase(Locale.ROOT);
    }
}
