package com.puntotres.packinglist.web;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.puntotres.packinglist.service.expediciones.ArticuloConsultado;
import com.puntotres.packinglist.service.expediciones.BuscadorArticulos.Sugerencia;
import com.puntotres.packinglist.service.expediciones.CatalogoArticulosErp;
import com.puntotres.packinglist.service.expediciones.ConexionMagaprod;
import com.puntotres.packinglist.service.expediciones.ErrorMagaprod;
import com.puntotres.packinglist.service.expediciones.ErrorMagaprod.Motivo;
import com.puntotres.packinglist.service.expediciones.EstadoExpedicion;
import com.puntotres.packinglist.service.expediciones.FabricaConexionesMagaprod;
import com.puntotres.packinglist.service.expediciones.FormularioCaja;
import com.puntotres.packinglist.service.expediciones.LineaEntregada;
import com.puntotres.packinglist.service.expediciones.MaterialExpedicion;

/**
 * La API JSON de la pantalla /expediciones: cada llamada es uno o varios
 * clics en el programa viejo del ERP ({@link ConexionMagaprod}).
 *
 * <p>Los errores contestan {@code {motivo, mensaje}} con el motivo de
 * {@link ErrorMagaprod}: la pantalla decide con él si deja corregir
 * ({@code DATOS}), pide volver a entrar ({@code SESION}), dice que no hay red
 * ({@code SIN_CONEXION}) o manda a mirar «En cajas» antes de repetir una línea
 * ({@code RESPUESTA_INCIERTA}).
 */
@RestController
@RequestMapping("/expediciones/api")
public class ExpedicionesApiController {

    private final ExpedicionEnCurso enCurso;
    private final FabricaConexionesMagaprod fabrica;
    private final CatalogoArticulosErp catalogo;

    public ExpedicionesApiController(ExpedicionEnCurso enCurso, FabricaConexionesMagaprod fabrica,
            CatalogoArticulosErp catalogo) {
        this.enCurso = enCurso;
        this.fabrica = fabrica;
        this.catalogo = catalogo;
    }

    // ------------------------------------------------------------ peticiones

    public record Entrar(String usuario, String password) {
    }

    public record AbrirExpedicion(Integer numero) {
    }

    public record ElegirCaja(String tipo, Integer numero, Integer palet) {
    }

    public record Consultar(String codigo, Boolean forzar) {
    }

    /** La cantidad como texto: llega con coma o con punto, como se teclee. */
    public record Confirmar(String cantidad) {
    }

    // ------------------------------------------------------------ respuestas

    public record Caja(String tipo, String tipoNombre, int numero, int palet) {
    }

    public record Estado(boolean conectado, String usuario, Integer expedicion, Caja caja, EstadoExpedicion erp,
            int articulosCatalogo) {
    }

    public record TipoVista(String id, String nombre) {
    }

    public record FormularioCajaVista(List<TipoVista> tipos, String tipoPropuesto, Integer cajaPropuesta,
            Integer paletPropuesto, Estado estado) {
    }

    public record Ficha(String codigo, String descripcion, String denominacionCatalogo, BigDecimal cantidadPropuesta,
            EstadoExpedicion erp) {
    }

    public record Material(String codigo, String descripcion, BigDecimal necesaria, BigDecimal servida,
            BigDecimal pendiente) {
    }

    public record Linea(String codigo, String descripcion, BigDecimal cantidad, Integer caja, Integer palet) {
    }

    public record Grabada(List<Linea> lineas, Estado estado) {
    }

    public record Fallo(Motivo motivo, String mensaje) {
    }

    // -------------------------------------------------------------- llamadas

    @GetMapping("/estado")
    public Estado estado() {
        return estadoActual();
    }

    @PostMapping("/entrar")
    public Estado entrar(@RequestBody Entrar peticion) {
        ConexionMagaprod nueva = fabrica.nueva();
        nueva.entrar(peticion.usuario(), peticion.password());
        enCurso.empezar(nueva);
        return estadoActual();
    }

    @PostMapping("/salir")
    public Estado salir() {
        enCurso.terminar();
        return estadoActual();
    }

    @PostMapping("/expedicion")
    public FormularioCajaVista abrirExpedicion(@RequestBody AbrirExpedicion peticion) {
        if (peticion.numero() == null) {
            throw new ErrorMagaprod(Motivo.DATOS, "Falta el número de expedición");
        }
        return vista(conexion().abrirExpedicion(peticion.numero()));
    }

    @PostMapping("/caja/formulario")
    public FormularioCajaVista formularioCaja() {
        return vista(conexion().abrirFormularioCaja());
    }

    @PostMapping("/caja")
    public Estado elegirCaja(@RequestBody ElegirCaja peticion) {
        if (peticion.numero() == null || peticion.palet() == null) {
            throw new ErrorMagaprod(Motivo.DATOS, "Faltan el número de caja o el palet");
        }
        conexion().elegirCaja(peticion.tipo(), peticion.numero(), peticion.palet());
        return estadoActual();
    }

    @PostMapping("/articulo/consultar")
    public Ficha consultar(@RequestBody Consultar peticion) {
        String codigo = catalogo.codigoParaErp(peticion.codigo());
        boolean forzar = peticion.forzar() == null || peticion.forzar();
        ArticuloConsultado ficha = conexion().consultarArticulo(codigo, forzar);
        catalogo.aprender(ficha.codigo(), ficha.descripcion());
        String delCatalogo = catalogo.buscar(ficha.codigo()).stream()
                .filter(s -> s.codigo().equalsIgnoreCase(ficha.codigo()))
                .map(Sugerencia::denominacion)
                .findFirst().orElse(null);
        return new Ficha(ficha.codigo(), ficha.descripcion(), delCatalogo, ficha.cantidadPropuesta(), ficha.estado());
    }

    @PostMapping("/articulo/confirmar")
    public Grabada confirmar(@RequestBody Confirmar peticion) {
        BigDecimal cantidad = cantidad(peticion.cantidad());
        List<LineaEntregada> lineas = conexion().confirmarCantidad(cantidad);
        return new Grabada(lineas.stream().map(ExpedicionesApiController::linea).toList(), estadoActual());
    }

    @PostMapping("/articulo/cancelar")
    public Estado cancelar() {
        conexion().cancelarArticulo();
        return estadoActual();
    }

    @GetMapping("/material")
    public List<Material> material() {
        List<MaterialExpedicion> material = conexion().material();
        catalogo.aprenderTodos(material.stream().map(m -> new Sugerencia(m.codigo(), m.descripcion())).toList());
        return material.stream()
                .map(m -> new Material(m.codigo(), m.descripcion(), m.necesaria(), m.servida(), m.pendiente()))
                .toList();
    }

    @GetMapping("/contenido")
    public List<Linea> contenido() {
        return conexion().contenido().stream().map(ExpedicionesApiController::linea).toList();
    }

    @GetMapping("/articulos")
    public List<Sugerencia> articulos(@RequestParam(name = "q", defaultValue = "") String q) {
        return catalogo.buscar(q);
    }

    @ExceptionHandler(ErrorMagaprod.class)
    public ResponseEntity<Fallo> error(ErrorMagaprod e) {
        HttpStatus estado = switch (e.getMotivo()) {
            case DATOS -> HttpStatus.BAD_REQUEST;
            case SESION -> HttpStatus.CONFLICT;
            case SIN_CONEXION, RESPUESTA_INCIERTA -> HttpStatus.BAD_GATEWAY;
        };
        return ResponseEntity.status(estado).body(new Fallo(e.getMotivo(), e.getMessage()));
    }

    // ------------------------------------------------------------- por dentro

    private ConexionMagaprod conexion() {
        ConexionMagaprod conexion = enCurso.conexion();
        if (conexion == null || !conexion.conectada()) {
            throw new ErrorMagaprod(Motivo.SESION, "No has entrado en el ERP");
        }
        return conexion;
    }

    private FormularioCajaVista vista(FormularioCaja formulario) {
        enCurso.recordarTipos(formulario.tipos());
        return new FormularioCajaVista(
                formulario.tipos().stream().map(t -> new TipoVista(t.id(), t.nombre())).toList(),
                formulario.tipoPropuesto(), formulario.cajaPropuesta(), formulario.paletPropuesto(), estadoActual());
    }

    private Estado estadoActual() {
        ConexionMagaprod c = enCurso.conexion();
        if (c == null || !c.conectada()) {
            return new Estado(false, null, null, null, null, catalogo.total());
        }
        ConexionMagaprod.CajaAbierta abierta = c.caja();
        Caja caja = abierta == null ? null
                : new Caja(abierta.tipoId(), enCurso.nombreTipo(abierta.tipoId()), abierta.numero(), abierta.palet());
        return new Estado(true, c.usuario(), c.expedicion(), caja, c.estado(), catalogo.total());
    }

    private static Linea linea(LineaEntregada l) {
        return new Linea(l.codigo(), l.descripcion(), l.cantidad(), l.caja(), l.palet());
    }

    /** {@code 12}, {@code 0,582} o {@code 0.582}; el punto como miles no se usa en una cantidad tecleada. */
    static BigDecimal cantidad(String texto) {
        String limpio = texto == null ? "" : texto.trim().replace(" ", "").replace(',', '.');
        if (!limpio.matches("\\d+(\\.\\d+)?|\\.\\d+")) {
            throw new ErrorMagaprod(Motivo.DATOS, "La cantidad «" + (texto == null ? "" : texto.trim())
                    + "» no es un número");
        }
        return new BigDecimal(limpio);
    }
}
