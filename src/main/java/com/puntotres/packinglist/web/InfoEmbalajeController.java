package com.puntotres.packinglist.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.puntotres.packinglist.config.ClienteConfig;
import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.config.CatalogoTaras;
import com.puntotres.packinglist.model.DatosHojaEmbalaje;
import com.puntotres.packinglist.model.EtiquetaInterior;
import com.puntotres.packinglist.persistence.ArchivoComentariosEmbalaje;
import com.puntotres.packinglist.persistence.ArchivoHojasEmbalaje;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.FotoCatalogo;
import com.puntotres.packinglist.persistence.HojaEmbalaje;
import com.puntotres.packinglist.persistence.ResumenHojaEmbalaje;
import com.puntotres.packinglist.persistence.Talleres;
import com.puntotres.packinglist.persistence.TemporadaGuardada;
import com.puntotres.packinglist.service.catalogo.CatalogoModelos;
import com.puntotres.packinglist.service.catalogo.FotosCatalogo;
import com.puntotres.packinglist.service.embalaje.ArticuloEmbalaje;
import com.puntotres.packinglist.service.embalaje.ArticulosEmbalaje;
import com.puntotres.packinglist.service.embalaje.HojasPorDestinacion;
import com.puntotres.packinglist.service.embalaje.InfoEmbalajeDocBuilder;
import com.puntotres.packinglist.service.embalaje.PedidoEmbalajeService;
import com.puntotres.packinglist.service.embalaje.RepartoCajas;

/**
 * «Etiqueta Info de Embalaje para Taller»: la hoja A4 que va pegada en el
 * sobre de etiquetas de un modelo. Tres pantallas: entrada (cliente y su
 * pedido) → formulario (una hoja por artículo, tantas veces como sobres) →
 * hojas antiguas (verlas, volver a bajarlas o importarlas al formulario).
 *
 * El controlador solo enruta: leer el pedido es de {@link PedidoEmbalajeService},
 * escribir el Word de {@link InfoEmbalajeDocBuilder}, guardar de
 * {@link ArchivoHojasEmbalaje} y pasar del formulario a los datos de
 * {@link HojaEmbalajeForm}.
 */
@Controller
public class InfoEmbalajeController {

    private static final MediaType TIPO_ZIP = MediaType.parseMediaType("application/zip");
    private static final MediaType TIPO_DOCX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    /** Mismo texto genérico que las etiquetas de artículo, para lo que no es nuestro mensaje. */
    private static final String MENSAJE_FORMATO_INESPERADO =
            "el fichero no tiene el formato esperado: revisa que sea el excel de pedido del cliente";

    private final PedidoEmbalajeService pedidoEmbalaje;
    private final ArchivoHojasEmbalaje archivo;
    private final ArchivoComentariosEmbalaje comentarios;
    private final InfoEmbalajeDocBuilder docBuilder;
    private final FotosCatalogo fotos;
    private final ArchivoTemporadas temporadas;
    private final CatalogoClientes catalogoClientes;
    private final EmbalajeEnCurso enCurso;
    private final Talleres talleres;
    private final CatalogoTaras taras;
    private final CatalogoModelos catalogo;

    public InfoEmbalajeController(PedidoEmbalajeService pedidoEmbalaje, ArchivoHojasEmbalaje archivo,
                                  ArchivoComentariosEmbalaje comentarios, InfoEmbalajeDocBuilder docBuilder,
                                  FotosCatalogo fotos, ArchivoTemporadas temporadas,
                                  CatalogoClientes catalogoClientes, EmbalajeEnCurso enCurso,
                                  Talleres talleres, CatalogoTaras taras, CatalogoModelos catalogo) {
        this.pedidoEmbalaje = pedidoEmbalaje;
        this.archivo = archivo;
        this.comentarios = comentarios;
        this.docBuilder = docBuilder;
        this.fotos = fotos;
        this.temporadas = temporadas;
        this.catalogoClientes = catalogoClientes;
        this.enCurso = enCurso;
        this.talleres = talleres;
        this.taras = taras;
        this.catalogo = catalogo;
    }

    // --- Pantalla 1: cliente y pedido ---

    @GetMapping("/info-embalaje")
    public String entrada(Model model) {
        model.addAttribute("clientes", vistaDeClientes());
        model.addAttribute("temporadasJs", temporadas.paraElDesplegable());
        return "info-embalaje";
    }

    @PostMapping("/info-embalaje/cargar")
    public String cargar(@RequestParam String cliente,
                         @RequestParam(required = false) Long temporadaGuardadaId,
                         @RequestParam(required = false) String temporada,
                         @RequestParam(required = false) MultipartFile pedido,
                         RedirectAttributes redirect) {
        if (!pedidoEmbalaje.soporta(cliente)) {
            redirect.addFlashAttribute("error",
                    "El cliente '" + cliente + "' todavía no tiene lector de pedido para la info de embalaje");
            return "redirect:/info-embalaje";
        }
        // Un excel subido a mano manda sobre el guardado; el guardado, solo si
        // es de este cliente y de pedido: el desplegable se rellena en el
        // navegador y cambiar de cliente después dejaría enviada la de otro.
        boolean conExcel = pedido != null && !pedido.isEmpty();
        Optional<TemporadaGuardada> guardada = conExcel ? Optional.empty()
                : temporadas.conPedidoParaElEnvio(temporadaGuardadaId, cliente);
        if (!conExcel && guardada.isEmpty()) {
            redirect.addFlashAttribute("error", temporadaGuardadaId != null
                    ? "La temporada elegida ya no existe o no es de este cliente: vuelve a elegirla "
                            + "o sube el excel de pedido"
                    : "Falta el excel de pedido del cliente: elige una temporada guardada o súbelo");
            return "redirect:/info-embalaje";
        }

        ArticulosEmbalaje leidos;
        try {
            byte[] excel = conExcel ? pedido.getBytes() : guardada.get().getExcelPedido();
            leidos = pedidoEmbalaje.articulosDe(cliente, excel);
        } catch (IllegalArgumentException e) {
            // Nuestras IllegalArgumentException ya llevan mensaje en español.
            redirect.addFlashAttribute("error", "No se pudo leer el pedido: "
                    + (e.getMessage() != null ? e.getMessage() : MENSAJE_FORMATO_INESPERADO));
            return "redirect:/info-embalaje";
        } catch (IOException | RuntimeException e) {
            redirect.addFlashAttribute("error", "No se pudo leer el pedido: " + MENSAJE_FORMATO_INESPERADO);
            return "redirect:/info-embalaje";
        }
        if (leidos.articulos().isEmpty()) {
            redirect.addFlashAttribute("error", "El excel de pedido no tiene ningún artículo: "
                    + "revisa que sea el de este cliente");
            return "redirect:/info-embalaje";
        }

        String nombreTemporada = temporada != null && !temporada.isBlank() ? temporada.trim()
                : guardada.map(TemporadaGuardada::getTemporada).orElse("");
        empezar(cliente, nombreTemporada, guardada.map(TemporadaGuardada::getId).orElse(null));
        enCurso.getArticulos().addAll(leidos.articulos());
        enCurso.getAvisos().addAll(leidos.avisos());
        return "redirect:/info-embalaje/formulario";
    }

    // --- Pantalla 2: el formulario ---

    @GetMapping("/info-embalaje/formulario")
    public String formulario(Model model) {
        if (enCurso.estaVacio()) {
            return "redirect:/info-embalaje";
        }
        DatosHojaEmbalaje partida = enCurso.getPartida();
        HojaEmbalajeForm formulario;
        if (partida != null) {
            formulario = HojaEmbalajeForm.desde(partida);
            elegido(partida).ifPresent(a -> {
                formulario.setFotoId(a.fotoId());
                if (partida.nombrePiel().isBlank()) {
                    // Las hojas de antes no llevaban la piel: la de hoy, si se sabe.
                    formulario.setNombrePiel(a.nombrePiel());
                }
            });
        } else {
            formulario = new HojaEmbalajeForm();
            formulario.setNumeroEnvio(archivo.siguienteNumeroEnvio());
        }
        model.addAttribute("enCurso", enCurso);
        model.addAttribute("articulosJs", enCurso.getArticulos());
        model.addAttribute("textosArticulos", OpcionesArticuloEmbalaje.textos(enCurso.getArticulos()));
        model.addAttribute("articuloElegido", partida == null ? -1
                : enCurso.getArticulos().indexOf(elegido(partida).orElse(null)));
        model.addAttribute("partida", partida);
        model.addAttribute("formulario", formulario);
        model.addAttribute("siguienteNumero", archivo.siguienteNumeroEnvio());
        // Lo que traiga una hoja importada y no esté en la lista (un taller que
        // no se ha dado de alta, un cartón sin tara) se ofrece igual.
        model.addAttribute("talleres", conElDeLaHoja(talleres.nombresActivos(), formulario.getTaller(),
                formulario::setTaller));
        model.addAttribute("cajas", conElDeLaHoja(taras.tamanosDeMayorAMenor(), formulario.getMedidaCaja(),
                formulario::setMedidaCaja));
        model.addAttribute("etiquetasInterior", conElDeLaHoja(EtiquetaInterior.OPCIONES,
                formulario.getEtiquetaInterior(), formulario::setEtiquetaInterior));
        model.addAttribute("bolsasConocidas", catalogo.textosConocidos(enCurso.getCliente()).bolsas());
        model.addAttribute("comentariosGuardados", comentarios.todos());
        model.addAttribute("hoy", LocalDate.now());
        model.addAttribute("unaPorDestinacion", HojasPorDestinacion.seSeparan(enCurso.getCliente()));
        return "info-embalaje-formulario";
    }

    /**
     * Guarda la hoja y devuelve el Word; en AMI, si hay varias destinaciones,
     * guarda una por destinación y devuelve un zip con sus Word (cabecera
     * {@code X-Hojas}, cuántas son). La pantalla lo pide con {@code fetch}
     * y descarga el blob en vez de enviar el formulario: así no se recarga,
     * lo tecleado sigue ahí para la hoja del siguiente artículo, y puede
     * enseñar con qué número se ha guardado (cabecera {@code X-Numero-Envio})
     * y cuál es el siguiente libre ({@code X-Siguiente-Numero}). El siguiente
     * lo dice el contador y no la pantalla: tras repetir el envío 270 de una
     * hoja importada, el 271 puede estar ya usado.
     * Sin JavaScript, el envío normal del formulario descarga igual el Word.
     */
    @PostMapping("/info-embalaje/generar")
    public ResponseEntity<?> generar(@ModelAttribute HojaEmbalajeForm form) throws IOException {
        // Los rechazos van en texto plano y no como redirección: quien llama
        // es el fetch de la pantalla, que enseña el texto tal cual.
        if (enCurso.estaVacio()) {
            return rechazo(HttpStatus.CONFLICT, "La sesión ha caducado o no hay pedido cargado: vuelve a "
                    + "cargar el pedido desde la entrada. No se ha guardado nada.");
        }
        // Una hoja sin artículo no le dice nada al taller y gastaría un número de envío.
        if (form.getReferencia() == null || form.getReferencia().isBlank()) {
            return rechazo(HttpStatus.BAD_REQUEST, "Elige o escribe el artículo: sin referencia no se "
                    + "ha guardado nada.");
        }
        DatosHojaEmbalaje datos = form.aDatos(enCurso, LocalDate.now(), archivo::siguienteNumeroEnvio);
        // El reparto va en la tabla de destinaciones y solo admite su formato:
        // una línea que no lo cumple no se puede colocar y no se imprime una
        // hoja que diga otra cosa que lo tecleado. La pantalla ya lo avisa al
        // escribir; esto es lo que vale sin JavaScript. Los avisos (cajas que
        // no suman la cantidad) no bloquean.
        RepartoCajas.Resultado reparto = RepartoCajas.de(datos);
        if (reparto.tieneErrores()) {
            return rechazo(HttpStatus.BAD_REQUEST, "Corrige el reparto en cajas, no se ha guardado nada:\n"
                    + String.join("\n", reparto.errores()));
        }
        byte[] foto = fotos.conBytes(form.getFotoId()).map(FotoCatalogo::getJpeg).orElse(null);
        // Primero el Word y luego guardar: una hoja que no se ha podido
        // escribir no debe gastar un número de envío ni salir en los antiguos.
        List<DatosHojaEmbalaje> hojas = HojasPorDestinacion.de(datos);
        Map<String, byte[]> words = new LinkedHashMap<>();
        for (DatosHojaEmbalaje hoja : hojas) {
            words.put(sinRepetir(InfoEmbalajeDocBuilder.nombreFichero(hoja), words), docBuilder.generar(hoja, foto));
        }
        byte[] contenido = hojas.size() == 1 ? words.values().iterator().next() : zip(words);
        HojaEmbalaje guardada = archivo.guardar(hojas, enCurso.getTemporadaId()).get(0);
        boolean tallerRecordado = recordarTaller(datos);
        String nombre = hojas.size() == 1 ? words.keySet().iterator().next()
                : InfoEmbalajeDocBuilder.nombreFichero(datos).replaceAll("\\.docx$", ".zip");
        return descarga(hojas.size() == 1 ? TIPO_DOCX : TIPO_ZIP, nombre, contenido)
                .header("X-Hojas", String.valueOf(hojas.size()))
                .header("X-Taller-Recordado", String.valueOf(tallerRecordado))
                .header("X-Hoja-Id", String.valueOf(guardada.getId()))
                .header("X-Numero-Envio", String.valueOf(guardada.getNumeroEnvio()))
                .header("X-Siguiente-Numero", String.valueOf(archivo.siguienteNumeroEnvio()))
                .body(contenido);
    }

    /**
     * Apunta en el catálogo dónde se hace el modelo, para la próxima hoja. El
     * modelo sale del artículo del pedido y no del campo oculto: con la
     * referencia corregida a mano, ese seguiría siendo el del artículo elegido.
     */
    private boolean recordarTaller(DatosHojaEmbalaje datos) {
        Optional<String> codigoModelo = enCurso.getArticulos().stream()
                .filter(a -> a.referencia().equals(datos.referencia()))
                .map(ArticuloEmbalaje::codigoModelo).findFirst();
        if (codigoModelo.isEmpty() || !talleres.enlazar(datos.cliente(), codigoModelo.get(), datos.taller())) {
            return false;
        }
        enCurso.getArticulos().replaceAll(a -> a.codigoModelo().equals(codigoModelo.get())
                ? a.conTaller(datos.taller()) : a);
        return true;
    }

    /**
     * Las opciones de un desplegable, con el valor de la hoja añadido si no
     * está. Si está escrito de otra forma (mayúsculas), la hoja pasa a decirlo
     * como en la lista, para que el desplegable lo encuentre.
     */
    private static List<String> conElDeLaHoja(List<String> opciones, String valor, Consumer<String> poner) {
        if (valor == null || valor.isBlank()) {
            return opciones;
        }
        Optional<String> igual = opciones.stream().filter(o -> o.equalsIgnoreCase(valor.trim())).findFirst();
        if (igual.isPresent()) {
            poner.accept(igual.get());
            return opciones;
        }
        List<String> todas = new ArrayList<>(opciones);
        todas.add(valor);
        return todas;
    }

    private static ResponseEntity<String> rechazo(HttpStatus estado, String motivo) {
        return ResponseEntity.status(estado)
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .body(motivo);
    }

    // --- Pantalla 3: hojas antiguas ---

    @GetMapping("/info-embalaje/antiguos")
    public String antiguos(@RequestParam(required = false) Long id, Model model) {
        List<ResumenHojaEmbalaje> hojas = archivo.todas();
        // Sin id se enseña la más reciente: el panel vacío no ayuda a nadie.
        Long elegidaId = id != null ? id : hojas.stream().findFirst().map(ResumenHojaEmbalaje::id).orElse(null);
        model.addAttribute("hojas", hojas);
        model.addAttribute("elegida", archivo.datosDe(elegidaId).orElse(null));
        model.addAttribute("elegidaId", elegidaId);
        return "info-embalaje-antiguos";
    }

    /**
     * Regenera el Word desde lo guardado. La foto no está en el snapshot: es la
     * principal del modelo en el catálogo de hoy, que es la que se gestiona en
     * {@code /catalogo}.
     */
    @GetMapping("/info-embalaje/antiguos/{id}/docx")
    public ResponseEntity<byte[]> descargarAntigua(@PathVariable Long id) throws IOException {
        Optional<DatosHojaEmbalaje> datos = archivo.datosDe(id);
        if (datos.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        byte[] foto = fotoPrincipal(datos.get().cliente(), datos.get().codigoModelo());
        byte[] contenido = docBuilder.generar(datos.get(), foto);
        return word(datos.get(), contenido).body(contenido);
    }

    /**
     * Lleva una hoja antigua al formulario como punto de partida. Si su
     * temporada sigue guardada (y es de pedido de ese cliente) se vuelve a leer
     * el pedido, para poder pasar a otro artículo; si no, o si ya no se deja
     * leer, el desplegable solo trae el artículo de la hoja. Eso no es un
     * error: la hoja guardada ya tiene todo lo que hace falta para repetirla o
     * corregirla, y una temporada borrada no debería impedirlo.
     */
    @PostMapping("/info-embalaje/importar")
    public String importar(@RequestParam Long id, RedirectAttributes redirect) {
        Optional<DatosHojaEmbalaje> datos = archivo.datosDe(id);
        if (datos.isEmpty()) {
            redirect.addFlashAttribute("error", "La hoja elegida ya no existe");
            return "redirect:/info-embalaje/antiguos";
        }
        Optional<HojaEmbalaje> hoja = archivo.hoja(id);
        // El taller, el de la columna: en las hojas antiguas el snapshot dice la
        // ciudad que se imprimió (TÁNGER) y la columna, el taller de la lista.
        DatosHojaEmbalaje partida = datos.get()
                .conTaller(hoja.map(HojaEmbalaje::getTaller).orElse(datos.get().taller()));
        Long temporadaId = hoja.map(HojaEmbalaje::getTemporadaId).orElse(null);
        Optional<TemporadaGuardada> guardada = temporadas.conPedidoParaElEnvio(temporadaId, partida.cliente());

        empezar(partida.cliente(), partida.temporada(), guardada.map(TemporadaGuardada::getId).orElse(null));
        enCurso.setPartida(partida);
        if (!partida.nombreCliente().isBlank()) {
            enCurso.setNombreCliente(partida.nombreCliente());
        }
        if (guardada.isPresent() && pedidoEmbalaje.soporta(partida.cliente())) {
            try {
                ArticulosEmbalaje leidos = pedidoEmbalaje.articulosDe(partida.cliente(), guardada.get().getExcelPedido());
                enCurso.getArticulos().addAll(leidos.articulos());
                enCurso.getAvisos().addAll(leidos.avisos());
            } catch (IOException | RuntimeException e) {
                enCurso.getAvisos().add("El pedido de la temporada " + guardada.get().getTemporada()
                        + " no se ha podido leer: solo se ofrece el artículo de la hoja importada");
            }
        }
        if (!partida.instruccionEspecial().isBlank()) {
            enCurso.getAvisos().add("La hoja importada llevaba la instrucción especial «"
                    + partida.instruccionEspecial() + "». Ese campo ya no existe: si hace falta, escríbela en "
                    + "los comentarios");
        }
        if (elegido(partida).isEmpty()) {
            if (!enCurso.getArticulos().isEmpty()) {
                enCurso.getAvisos().add("La referencia " + partida.referencia() + " · " + partida.codigoColor()
                        + " de la hoja importada ya no está en el pedido de la temporada");
            }
            enCurso.getArticulos().add(0, articuloDe(partida));
        }
        return "redirect:/info-embalaje/formulario";
    }

    // --- Internos ---

    /** Deja la sesión lista para un pedido nuevo, sin nada del anterior. */
    private void empezar(String cliente, String temporada, Long temporadaId) {
        enCurso.reiniciar();
        enCurso.setCliente(cliente);
        enCurso.setNombreCliente(nombreDe(cliente));
        enCurso.setTemporada(temporada);
        enCurso.setTemporadaId(temporadaId);
    }

    /** El artículo del pedido cargado que corresponde a la hoja importada. */
    private Optional<ArticuloEmbalaje> elegido(DatosHojaEmbalaje partida) {
        return enCurso.getArticulos().stream()
                .filter(a -> a.referencia().equals(partida.referencia())
                        && a.codigoColor().equals(partida.codigoColor()))
                .findFirst();
    }

    /**
     * El artículo de una hoja guardada, para el desplegable cuando no hay
     * pedido del que sacarlo. La foto se busca en el catálogo igual que al
     * descargar una antigua: si no, la misma hoja saldría con foto desde la
     * pantalla de antiguos y sin ella al generarla desde el formulario.
     */
    private ArticuloEmbalaje articuloDe(DatosHojaEmbalaje datos) {
        Long fotoId = fotos.principalDe(datos.cliente(), datos.codigoModelo()).orElse(null);
        return new ArticuloEmbalaje(datos.referencia(), datos.codigoColor(), datos.descripcionColor(),
                datos.nombreBolso(), datos.codigoModelo(), fotoId, datos.medidaCaja(), datos.unidadesPorCaja(),
                datos.bolsaTela(), datos.etiquetaInterior(), datos.nombrePiel(),
                talleres.nombreDelModelo(datos.cliente(), datos.codigoModelo()), datos.destinaciones());
    }

    private byte[] fotoPrincipal(String cliente, String codigoModelo) {
        return fotos.principalDe(cliente, codigoModelo)
                .flatMap(fotos::conBytes)
                .map(FotoCatalogo::getJpeg).orElse(null);
    }

    /** Dos destinos que solo se diferencian en caracteres no válidos darían el mismo fichero en el zip. */
    private static String sinRepetir(String nombre, Map<String, byte[]> usados) {
        String libre = nombre;
        for (int i = 2; usados.containsKey(libre); i++) {
            libre = nombre.replaceAll("\\.docx$", " (" + i + ").docx");
        }
        return libre;
    }

    private static byte[] zip(Map<String, byte[]> ficheros) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(salida)) {
            for (Map.Entry<String, byte[]> fichero : ficheros.entrySet()) {
                zip.putNextEntry(new ZipEntry(fichero.getKey()));
                zip.write(fichero.getValue());
                zip.closeEntry();
            }
        }
        return salida.toByteArray();
    }

    private static ResponseEntity.BodyBuilder word(DatosHojaEmbalaje datos, byte[] contenido) {
        return descarga(TIPO_DOCX, InfoEmbalajeDocBuilder.nombreFichero(datos), contenido);
    }

    private static ResponseEntity.BodyBuilder descarga(MediaType tipo, String nombre, byte[] contenido) {
        return ResponseEntity.ok()
                .contentType(tipo)
                .contentLength(contenido.length)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nombre, StandardCharsets.UTF_8)
                        .build().toString());
    }

    /**
     * Catálogo para el desplegable: todos los clientes, marcando los que aún
     * no tienen lector de pedido para que la pantalla los apague en vez de
     * esconderlos (la misma forma que las etiquetas de artículo).
     */
    private Map<String, Map<String, String>> vistaDeClientes() {
        Map<String, Map<String, String>> vista = new LinkedHashMap<>();
        catalogoClientes.getClientes().forEach((clave, config) -> {
            Map<String, String> datos = new LinkedHashMap<>();
            datos.put("nombre", nombreDe(config, clave));
            datos.put("disponible", String.valueOf(pedidoEmbalaje.soporta(clave)));
            datos.put("placeholderTemporada", config.getPlaceholderTemporada() != null
                    ? config.getPlaceholderTemporada() : "");
            vista.put(clave, datos);
        });
        return vista;
    }

    private String nombreDe(String clave) {
        // clientePara y no getClientes(): una hoja guardada de un cliente
        // inactivo sigue enseñando su nombre.
        ClienteConfig config = catalogoClientes.clientePara(clave).orElse(null);
        return config == null ? clave : nombreDe(config, clave);
    }

    private static String nombreDe(ClienteConfig config, String clave) {
        return config.getNombre() != null && !config.getNombre().isBlank() ? config.getNombre() : clave;
    }
}
