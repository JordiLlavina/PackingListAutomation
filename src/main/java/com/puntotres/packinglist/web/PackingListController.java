package com.puntotres.packinglist.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.config.ClienteConfig;
import com.puntotres.packinglist.config.CatalogoClientes;
import com.puntotres.packinglist.config.TipoPlantilla;
import com.puntotres.packinglist.config.CatalogoTaras;
import com.puntotres.packinglist.model.CajaData;
import com.puntotres.packinglist.model.DatosEnvio;
import com.puntotres.packinglist.model.DestinoData;
import com.puntotres.packinglist.model.EnvioInput;
import com.puntotres.packinglist.model.OrigenPeso;
import com.puntotres.packinglist.model.PaletData;
import com.puntotres.packinglist.model.VolcadoErpData;
import com.puntotres.packinglist.persistence.ArchivoTemporadas;
import com.puntotres.packinglist.persistence.TablaColores;
import com.puntotres.packinglist.persistence.TemporadaGuardada;
import com.puntotres.packinglist.service.AprendizajePesos;
import com.puntotres.packinglist.service.CatalogoPedido;
import com.puntotres.packinglist.service.ClaudeEnvioExtractionService;
import com.puntotres.packinglist.service.EnvioImportado;
import com.puntotres.packinglist.service.ExcelGenerado;
import com.puntotres.packinglist.service.PackingListGenerationService;
import com.puntotres.packinglist.service.PackingPuntotresDocBuilder;
import com.puntotres.packinglist.service.PedidoCompletionService;
import com.puntotres.packinglist.service.ValidadorResumenExtraccion;
import com.puntotres.packinglist.service.VolcadoErpExcelBuilder;
import com.puntotres.packinglist.service.VolcadoErpGenerationService;
import com.puntotres.packinglist.service.etiquetas.AvisoEtiqueta;
import com.puntotres.packinglist.service.etiquetas.CampoEtiquetas;
import com.puntotres.packinglist.service.etiquetas.EtiquetasGenerationService;
import com.puntotres.packinglist.service.etiquetas.GeneradorEtiquetasCliente;
import com.puntotres.packinglist.service.etiquetas.ResultadoEtiquetas;

import jakarta.validation.Valid;

/**
 * Asistente web de generación de packing lists en tres pantallas:
 * entrada (pegar JSON + cabecera) → revisión (avisos y pesos editables)
 * → resultados (descarga de excels). Orquesta los mismos servicios que
 * {@code Main.java}, con el estado del envío en la sesión HTTP.
 *
 * Las etiquetas de caja salen en el mismo /generar que los packing lists:
 * el único archivo que hacían falta —el excel de pedido del cliente— se
 * sube en la pantalla de entrada, así que no hay paso intermedio.
 *
 * Su primera pantalla vive en /packing-list: la raíz es el menú
 * (MenuController), desde el que se llega también a las etiquetas de
 * artículo, que son un flujo aparte.
 */
@Controller
public class PackingListController {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** La misma fecha en el nombre del Packing Puntotres: corta y sin barras. */
    private static final DateTimeFormatter FORMATO_FECHA_CORTA = DateTimeFormatter.ofPattern("dd-MM-yy");
    private static final MediaType TIPO_XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType TIPO_DOCX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private final PreparacionRevisionService preparacion;
    private final ClaudeEnvioExtractionService extractorClaude;
    private final ValidadorResumenExtraccion validadorResumen;
    private final PackingListGenerationService generador;
    private final VolcadoErpGenerationService generadorVolcado;
    private final VolcadoErpExcelBuilder constructorVolcado;
    private final PackingPuntotresDocBuilder constructorPackingPuntotres;
    private final PedidoCompletionService completadorPedidos;
    private final EtiquetasGenerationService etiquetasService;
    private final CatalogoClientes catalogoClientes;
    private final CatalogoTaras catalogoTaras;
    private final ObjectMapper mapper;
    private final ArchivoTemporadas archivoTemporadas;
    private final AtributosEntrada atributosEntrada;
    private final EnvioEnCurso envioEnCurso;
    private final TallerEnCurso tallerEnCurso;
    private final AprendizajePesos aprendizajePesos;
    private final SesionesGuardadas sesiones;
    private final TablaColores tablaColores;

    /** La tabla de colores de un cliente (Colores y Pieles), código → nombre. */
    private Map<String, String> coloresDe(String claveCliente) {
        Map<String, String> colores = new LinkedHashMap<>();
        tablaColores.de(claveCliente)
                .forEach(color -> colores.put(color.getCodigo(), color.getDescripcion()));
        return colores;
    }

    public PackingListController(PreparacionRevisionService preparacion,
                                 ClaudeEnvioExtractionService extractorClaude,
                                 ValidadorResumenExtraccion validadorResumen,
                                 PackingListGenerationService generador,
                                 VolcadoErpGenerationService generadorVolcado,
                                 VolcadoErpExcelBuilder constructorVolcado,
                                 PackingPuntotresDocBuilder constructorPackingPuntotres,
                                 PedidoCompletionService completadorPedidos,
                                 EtiquetasGenerationService etiquetasService,
                                 CatalogoClientes catalogoClientes,
                                 CatalogoTaras catalogoTaras,
                                 ObjectMapper mapper,
                                 ArchivoTemporadas archivoTemporadas,
                                 AtributosEntrada atributosEntrada,
                                 EnvioEnCurso envioEnCurso,
                                 TallerEnCurso tallerEnCurso,
                                 AprendizajePesos aprendizajePesos,
                                 SesionesGuardadas sesiones,
                                 TablaColores tablaColores) {
        this.sesiones = sesiones;
        this.tablaColores = tablaColores;
        this.preparacion = preparacion;
        this.extractorClaude = extractorClaude;
        this.validadorResumen = validadorResumen;
        this.generador = generador;
        this.generadorVolcado = generadorVolcado;
        this.constructorVolcado = constructorVolcado;
        this.constructorPackingPuntotres = constructorPackingPuntotres;
        this.completadorPedidos = completadorPedidos;
        this.etiquetasService = etiquetasService;
        this.catalogoClientes = catalogoClientes;
        this.catalogoTaras = catalogoTaras;
        this.mapper = mapper;
        this.archivoTemporadas = archivoTemporadas;
        this.atributosEntrada = atributosEntrada;
        this.envioEnCurso = envioEnCurso;
        this.tallerEnCurso = tallerEnCurso;
        this.aprendizajePesos = aprendizajePesos;
    }

    // --- Paso 1: entrada ---

    @GetMapping("/packing-list")
    public String entrada(Model model) {
        if (!model.containsAttribute("envioForm")) {
            // La entrada abre en "CON IMAGEN": es la vía por la que llegan
            // casi todos los envíos, así que no hay que elegirla cada vez.
            model.addAttribute("envioForm", formularioNuevo("CLAUDE", null));
        }
        anadirAtributosDeClientes(model);
        return "entrada";
    }

    @PostMapping("/importar")
    public String importar(@Valid @ModelAttribute EnvioForm envioForm,
                           BindingResult errores, Model model) {
        boolean modoClaude = "CLAUDE".equals(envioForm.getModo());

        // El JSON y las imágenes se validan aquí y no con @NotBlank porque
        // solo es obligatorio el del modo activo. El modo FORMULARIO
        // serializa el formulario al mismo campo json antes de enviar, así
        // que a partir de aquí es indistinguible del modo JSON.
        if (modoClaude) {
            if (imagenesDe(envioForm).isEmpty()) {
                errores.rejectValue("imagenes", "imagenes.obligatorias",
                        "Sube al menos una imagen o un PDF del packing list");
            }
        } else if (envioForm.getJson() == null || envioForm.getJson().isBlank()) {
            errores.rejectValue("json", "json.obligatorio",
                    "FORMULARIO".equals(envioForm.getModo())
                            ? "El formulario está vacío: añade al menos una destinación con sus cajas"
                            : "Pega el JSON del envío");
        }
        if (errores.hasErrors()) {
            anadirAtributosDeClientes(model);
            return "entrada";
        }

        ClienteConfig cliente = catalogoClientes.clientePara(envioForm.getCliente()).orElse(null);
        if (cliente == null) {
            errores.rejectValue("cliente", "cliente.desconocido", "Cliente desconocido: " + envioForm.getCliente());
            anadirAtributosDeClientes(model);
            return "entrada";
        }

        // El excel de pedido se resuelve ANTES de extraer, no después: en modo
        // CLAUDE su catálogo viaja en la misma petición para que el modelo
        // pueda contrastar lo que lee en las hojas manuscritas. Se guarda
        // aunque el cliente no lo use en el packing list: AMI lo necesita
        // para sus etiquetas de caja.
        PedidoDeTemporada pedido = resolverPedidoDeTemporada(envioForm);
        CatalogoPedido.Catalogo catalogo = modoClaude
                ? CatalogoPedido.para(cliente.getPlantilla(), pedido.excel(),
                        coloresDe(envioForm.getCliente()))
                : CatalogoPedido.Catalogo.vacio();

        EnvioInput envio;
        if (modoClaude) {
            try {
                envio = extractorClaude.extraer(aAdjuntos(imagenesDe(envioForm)),
                        cliente.getPlantilla(), catalogo.texto());
            } catch (ClaudeEnvioExtractionService.ExtraccionException | IOException e) {
                model.addAttribute("errorJson",
                        "No se pudo extraer el packing list con la IA: " + e.getMessage());
                anadirAtributosDeClientes(model);
                return "entrada";
            }
        } else {
            try {
                envio = mapper.readValue(envioForm.getJson(), EnvioInput.class);
            } catch (JsonProcessingException e) {
                model.addAttribute("errorJson", "El JSON no es válido: " + e.getOriginalMessage());
                anadirAtributosDeClientes(model);
                return "entrada";
            }
        }
        if (envio.getDestinos() == null || envio.getDestinos().isEmpty()) {
            model.addAttribute("errorJson", modoClaude
                    ? "La IA no ha encontrado ninguna destinación en los documentos"
                    : "El JSON no contiene ninguna destinación ('destinos')");
            anadirAtributosDeClientes(model);
            return "entrada";
        }

        // Único punto del proyecto que BLOQUEA: si la extracción no cuadra
        // con los recuentos que las propias hojas declaran, lo más probable
        // es que falte una hoja en el escaneo, y eso no se arregla en la
        // revisión. El JSON extraído se vuelca al textarea (modo JSON) para
        // no perder el trabajo de la API y poder corregirlo a mano.
        ValidadorResumenExtraccion.ResultadoResumen resumen =
                validadorResumen.validar(envio, cliente);
        if (!resumen.errores().isEmpty()) {
            model.addAttribute("errorJson", "La extracción no cuadra con el resumen de "
                    + "las hojas: " + String.join(" · ", resumen.errores()));
            try {
                envioForm.setJson(mapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(envio));
                envioForm.setModo("JSON");
            } catch (JsonProcessingException e) {
                // Sin JSON que enseñar, el error ya explica el problema.
            }
            anadirAtributosDeClientes(model);
            return "entrada";
        }

        DatosEnvio cabecera = new DatosEnvio();
        cabecera.setTemporada(envioForm.getTemporada());
        cabecera.setNumeroFactura(envioForm.getNumeroFactura());
        cabecera.setFechaFactura(envioForm.getFechaFactura());
        cabecera.setFechaEnvio(envioForm.getFechaEnvio());
        cabecera.setClaveCliente(envioForm.getCliente());
        // Solo lo usa el volcado ERP; vacío significa columna "Comanda" en blanco.
        cabecera.setNumeroComanda(envioForm.getNumeroComanda());
        // Ciudad/país del proveedor: solo tienen sentido para AMI; en blanco
        // se aplica el valor por defecto (BADALONA/SPAIN) en el generador.
        cabecera.setCiudadProveedor(envioForm.getCiudadProveedor());
        cabecera.setPaisProveedor(envioForm.getPaisProveedor());

        // La cadena que va del JSON a la pantalla de revisión —importar,
        // resolver destinaciones, completar pedidos, asignar palets, inferir
        // pesos— la comparten las cuatro vías de entrada: vive en
        // PreparacionRevisionService.
        List<String> avisosPrevios = new ArrayList<>(resumen.avisos());
        avisosPrevios.addAll(pedido.avisos());
        avisosPrevios.addAll(catalogo.avisos());
        if (modoClaude) {
            avisosPrevios.add(0, "Datos extraídos por la IA a partir de "
                    + imagenesDe(envioForm).size() + " documento(s)"
                    + (catalogo.estaVacio() ? ""
                            : ", con el pedido de la temporada delante para contrastar "
                                    + "referencias, colores y tallas")
                    + ": revisa referencias, tallas y cantidades antes de generar");
        }

        // Este envío no viene de un taller: si quedaba una entrega a medias en
        // sesión, el enlace de "volver al ajuste" llevaría a datos de otro
        // envío.
        tallerEnCurso.reiniciar();
        preparacion.preparar(envio, cabecera, cliente, pedido.excel(), pedido.nombre(),
                avisosPrevios, envioEnCurso);
        // «CON TEXTO» es la vía de pruebas: ni sesión guardada ni pesos
        // aprendidos.
        envioEnCurso.setDePrueba("JSON".equals(envioForm.getModo()));
        sesiones.guardar(envioEnCurso);
        return "redirect:/revision";
    }

    // --- Sesiones guardadas («Cargar Sesión») ---

    /** Carga una sesión guardada y va directo a la revisión. */
    @PostMapping("/packing-list/sesiones/{id}/cargar")
    public String cargarSesion(@PathVariable Long id, RedirectAttributes redirect) {
        boolean cargada;
        try {
            cargada = sesiones.cargar(id, envioEnCurso);
        } catch (RuntimeException e) {
            redirect.addFlashAttribute("errorJson", "No se ha podido cargar la sesión: " + e.getMessage());
            redirect.addFlashAttribute("envioForm", formularioNuevo("SESION", null));
            return "redirect:/packing-list";
        }
        if (!cargada) {
            redirect.addFlashAttribute("errorJson", "Esa sesión ya no existe: se ha eliminado");
            redirect.addFlashAttribute("envioForm", formularioNuevo("SESION", null));
            return "redirect:/packing-list";
        }
        // Los excels del taller no se guardan con la sesión: si quedaba una
        // entrega a medias, "volver al ajuste" llevaría a la de otro envío.
        tallerEnCurso.reiniciar();
        return "redirect:/revision";
    }

    /** Elimina una sesión guardada y vuelve a la lista del mismo cliente. */
    @PostMapping("/packing-list/sesiones/{id}/eliminar")
    public String eliminarSesion(@PathVariable Long id, RedirectAttributes redirect) {
        Optional<String> cliente = sesiones.eliminar(id, envioEnCurso);
        redirect.addFlashAttribute("mensaje", cliente.isPresent()
                ? "Sesión eliminada" : "Esa sesión ya estaba eliminada");
        redirect.addFlashAttribute("envioForm", formularioNuevo("SESION", cliente.orElse(null)));
        return "redirect:/packing-list";
    }

    /** El formulario de entrada en blanco, con las fechas de hoy, en el modo y el cliente dados. */
    private static EnvioForm formularioNuevo(String modo, String cliente) {
        EnvioForm form = new EnvioForm();
        form.setModo(modo);
        form.setCliente(cliente);
        // Lo normal es que el taller mande el excel a su manera. Se pone aquí
        // y no en EnvioForm: una petición que no diga el formato no debe
        // tomarse por un excel que haya que convertir.
        form.setFormatoExcel(EnvioForm.FORMATO_TALLER);
        String hoy = LocalDate.now().format(FORMATO_FECHA);
        form.setFechaFactura(hoy);
        form.setFechaEnvio(hoy);
        return form;
    }

    /** El excel de pedido del envío, de donde salga, con lo que haya que avisar. */
    private record PedidoDeTemporada(byte[] excel, String nombre, List<String> avisos) {
    }

    /**
     * El excel de pedido: el que se acabe de subir o, si no hay, el de la
     * temporada guardada que se haya elegido.
     *
     * Las temporadas guardadas existen justamente por esto: el pedido de una
     * temporada es el mismo documento durante meses y buscarlo en el disco en
     * cada envío es trabajo repetido. Un fichero subido a mano manda sobre el
     * guardado, pero si no se deja leer se sigue probando la temporada: mejor
     * el pedido de la temporada que ninguno, y el aviso ya dice lo que ha
     * pasado.
     */
    private PedidoDeTemporada resolverPedidoDeTemporada(EnvioForm envioForm) {
        List<String> avisos = new ArrayList<>();
        MultipartFile pedidoSubido = envioForm.getPedidoCliente();
        if (pedidoSubido != null && !pedidoSubido.isEmpty()) {
            try {
                return new PedidoDeTemporada(pedidoSubido.getBytes(),
                        pedidoSubido.getOriginalFilename(), avisos);
            } catch (IOException e) {
                avisos.add("No se ha podido leer el excel de pedido subido: " + e.getMessage());
            }
        }
        if (envioForm.getTemporadaGuardadaId() == null) {
            return new PedidoDeTemporada(null, null, avisos);
        }
        TemporadaGuardada guardada = archivoTemporadas
                .conPedidoParaElEnvio(envioForm.getTemporadaGuardadaId(), envioForm.getCliente())
                .orElse(null);
        if (guardada == null) {
            avisos.add("La temporada guardada que se eligió ya no está disponible: "
                    + "el envío va sin excel de pedido");
            return new PedidoDeTemporada(null, null, avisos);
        }
        return new PedidoDeTemporada(guardada.getExcelPedido(), guardada.getNombreFicheroPedido(), avisos);
    }

    // --- Paso 2: revisión ---

    @GetMapping("/revision")
    public String revision(Model model, RedirectAttributes redirect) {
        if (envioEnCurso.estaVacio()) {
            return sinEnvio(redirect);
        }
        model.addAttribute("destinos", montarVistaDestinos());
        model.addAttribute("avisosImportacion", envioEnCurso.getImportado().getAvisos());
        model.addAttribute("avisosPalets", envioEnCurso.getAvisosPalets());
        model.addAttribute("avisosInferencia", envioEnCurso.getAvisosInferencia());
        model.addAttribute("cajasSinPalet", envioEnCurso.getCajasSinPalet());
        // Tamaños con tara conocida para el desplegable de la columna TAMAÑO,
        // de la caja más grande a la más pequeña.
        model.addAttribute("tamanosCaja", catalogoTaras.tamanosDeMayorAMenor());
        // El peso de palet con el que se cuenta si no se teclea ninguno: la
        // columna "Palet (Kg)" lo enseña en gris, sin ceros de sobra ("10").
        model.addAttribute("taraPaletDefecto",
                BigDecimal.valueOf(PaletData.TARA_DEFECTO_KG).stripTrailingZeros().toPlainString());
        // Si el envío viene de una entrega de taller se puede volver a su
        // pantalla de ajuste sin resubir los excels.
        model.addAttribute("vieneDeTaller", !tallerEnCurso.estaVacio());
        // El Packing Puntotres también en una sesión cargada de un envío de
        // taller: los excels del taller ya no están, pero el reparto sí.
        model.addAttribute("ofrecePackingPuntotres",
                !tallerEnCurso.estaVacio() || envioEnCurso.isDeTaller());
        // Con qué clave recuerda el navegador las destinaciones plegadas.
        model.addAttribute("claveEnvio", envioEnCurso.getSesionId() == null
                ? "prueba" : String.valueOf(envioEnCurso.getSesionId()));
        model.addAttribute("avisoGuardado", envioEnCurso.getAvisoGuardado());
        return "revision";
    }

    @PostMapping("/recalcular")
    public String recalcular(@ModelAttribute RevisionForm revisionForm, RedirectAttributes redirect) {
        if (envioEnCurso.estaVacio()) {
            return sinEnvio(redirect);
        }
        aplicarEdicionesYReinferir(revisionForm);
        sesiones.guardar(envioEnCurso);
        return "redirect:/revision";
    }

    /**
     * Despliega una fila compactada en sus cajas (o la vuelve a plegar). Aplica
     * ANTES las ediciones del formulario: el triángulo es un submit de la misma
     * tabla, así que lo ya tecleado no se pierde al desplegar.
     */
    @PostMapping("/alternar-fila")
    public String alternarFila(@RequestParam int destino, @RequestParam int indice,
                               @ModelAttribute RevisionForm revisionForm,
                               RedirectAttributes redirect) {
        if (envioEnCurso.estaVacio()) {
            return sinEnvio(redirect);
        }
        aplicarEdicionesYReinferir(revisionForm);
        envioEnCurso.alternarFilaDesplegada(destino, indice);
        sesiones.guardar(envioEnCurso);
        return "redirect:/revision";
    }

    /**
     * El Packing Puntotres: la hoja de trabajo del operario en Word, con las
     * cajas y palets de la revisión ordenados y comprimidos para imprimirla.
     * Es un submit del formulario de la revisión, así que aplica ANTES lo
     * tecleado, igual que el recálculo; pero responde con la descarga en vez
     * de redirigir, de ahí que devuelva {@code Object}: la única vuelta a la
     * entrada es la de "no hay envío en curso", con su mensaje de siempre.
     */
    @PostMapping("/packing-puntotres")
    public Object packingPuntotres(@ModelAttribute RevisionForm revisionForm,
                                   RedirectAttributes redirect) throws IOException {
        if (envioEnCurso.estaVacio()) {
            return sinEnvio(redirect);
        }
        aplicarEdicionesYReinferir(revisionForm);
        sesiones.guardar(envioEnCurso);

        DatosEnvio cabecera = envioEnCurso.getCabecera();
        String nombreCliente = catalogoClientes.clientePara(cabecera.getClaveCliente())
                .map(ClienteConfig::getNombre)
                .orElse(cabecera.getClaveCliente());
        List<PackingPuntotresDocBuilder.Destino> destinos = envioEnCurso.getImportado().getDestinos()
                .stream()
                .map(destino -> new PackingPuntotresDocBuilder.Destino(
                        destino.getDestino().getNombreDestino(),
                        destino.getDestino().getCajas(), destino.getPalets()))
                .toList();
        byte[] documento = constructorPackingPuntotres.generar(cabecera, nombreCliente, destinos);

        String nombreFichero = nombreDelPackingPuntotres(cabecera, nombreCliente);
        return ResponseEntity.ok()
                .contentType(TIPO_DOCX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition
                        .attachment().filename(nombreFichero, StandardCharsets.UTF_8).build().toString())
                .body(documento);
    }

    /**
     * "Packing P3 - AMI 24-07-26.docx": cliente y fecha de envío, que es como
     * se busca en la carpeta de descargas el papel de un envío concreto. La
     * factura no entra —no es un dato del trabajo, igual que en la cabecera
     * del documento— y los caracteres que Windows no admite en un nombre de
     * fichero se sustituyen, porque el nombre del cliente sale del catálogo
     * y puede traer cualquier cosa ("A.P.C.", una barra).
     */
    private static String nombreDelPackingPuntotres(DatosEnvio cabecera, String nombreCliente) {
        return ("Packing P3 - " + nombreCliente + " " + fechaCorta(cabecera.getFechaEnvio()) + ".docx")
                .replaceAll("[\\\\/:*?\"<>|]+", "_");
    }

    /**
     * La fecha de envío (dd/MM/yyyy) en dd-MM-yy. Una fecha que falte o que no
     * se entienda cae a la de hoy en vez de tumbar la descarga: el nombre del
     * fichero no es sitio donde parar un envío.
     */
    private static String fechaCorta(String fechaEnvio) {
        try {
            return LocalDate.parse(fechaEnvio, FORMATO_FECHA).format(FORMATO_FECHA_CORTA);
        } catch (RuntimeException sinFecha) {
            return LocalDate.now().format(FORMATO_FECHA_CORTA);
        }
    }

    @PostMapping("/generar")
    public String generar(@ModelAttribute RevisionForm revisionForm, RedirectAttributes redirect) {
        if (envioEnCurso.estaVacio()) {
            return sinEnvio(redirect);
        }
        aplicarEdicionesYReinferir(revisionForm);
        sesiones.guardar(envioEnCurso);

        List<ExcelGenerado> excels = new ArrayList<>();
        List<String> avisosGeneracion = new ArrayList<>();
        VolcadoErpData volcado;
        try {
            DatosEnvio cabecera = envioEnCurso.getCabecera();
            ClienteConfig cliente = catalogoClientes.clientePara(cabecera.getClaveCliente())
                    .orElseThrow(() -> new IllegalStateException(
                            "Cliente desconocido: " + cabecera.getClaveCliente()));
            // El MODÈLE de APC sale de la Désignation del excel de pedido. Se
            // rellena aquí y no al importar para que siga a la referencia
            // aunque se haya corregido en la revisión.
            if (cliente.getPlantilla() == TipoPlantilla.APC) {
                avisosGeneracion.addAll(completadorPedidos.completarModelos(
                        envioEnCurso.getImportado().getDestinos(),
                        envioEnCurso.getExcelPedidoCliente()));
                // Un color tecleado en la revisión ("GAU") sale también como
                // código-nombre. Sus avisos ya se dieron al importar.
                preparacion.normalizarColoresApc(envioEnCurso.getImportado().getDestinos(),
                        envioEnCurso.getCabecera().getClaveCliente(),
                        envioEnCurso.getExcelPedidoCliente());
            }
            List<CajaData> todasLasCajas = new ArrayList<>();
            for (EnvioImportado.DestinoImportado destino : envioEnCurso.getImportado().getDestinos()) {
                DestinoData datos = destino.getDestino();
                // Cliente con catálogo de destinos (APC): una destinación
                // fuera del catálogo no tiene datos con que rellenar su
                // plantilla; se avisa y se salta en vez de abortar el envío.
                if (!cliente.getDestinos().isEmpty()
                        && cliente.destinoPara(datos.getNombreDestino()).isEmpty()) {
                    avisosGeneracion.add("Destinación '" + datos.getNombreDestino()
                            + "' sin datos configurados para " + cliente.getNombre()
                            + ": packing no generado");
                    // El volcado ERP es del envío completo: sus cajas cuentan igual.
                    todasLasCajas.addAll(datos.getCajas());
                    continue;
                }
                // La factura ya no es obligatoria en la entrada: una
                // destinación que llega aquí sin ninguna sale con la celda en
                // blanco, y se dice, en vez de parar el envío entero.
                if (!tieneTexto(cabecera.facturaPara(datos))) {
                    avisosGeneracion.add("Destinación '" + datos.getNombreDestino()
                            + "' sin número de factura: su packing list sale con la factura en blanco");
                }
                excels.addAll(generador.generar(datos, destino.getPalets(), cabecera, cliente));
                todasLasCajas.addAll(datos.getCajas());
            }
            // El volcado ERP agrupa TODAS las cajas del envío (todas las
            // destinaciones) por referencia+talla+color, un excel por envío.
            volcado = generadorVolcado.generar(todasLasCajas, cabecera, facturasDelEnvio());
        } catch (IOException | RuntimeException e) {
            redirect.addFlashAttribute("error",
                    "No se pudieron generar los excels: " + e.getMessage());
            return "redirect:/revision";
        }
        if (excels.isEmpty() && !avisosGeneracion.isEmpty()) {
            redirect.addFlashAttribute("error", "No se pudo generar ningún packing list. "
                    + String.join(" · ", avisosGeneracion));
            return "redirect:/revision";
        }
        avisosGeneracion.addAll(aprenderPesos());
        envioEnCurso.getExcels().clear();
        envioEnCurso.getExcels().addAll(excels);
        envioEnCurso.getAvisosGeneracion().clear();
        envioEnCurso.getAvisosGeneracion().addAll(avisosGeneracion);
        envioEnCurso.setVolcadoErp(volcado);
        // Las etiquetas se rehacen en el mismo paso: regenerar invalidaría las
        // ya hechas de todos modos (pesos y cajas pueden haber cambiado).
        generarEtiquetasDelEnvio();
        return "redirect:/resultados";
    }

    /**
     * Guarda en el catálogo lo que pesa una unidad de cada referencia pesada
     * en el envío (ver {@link AprendizajePesos}). Se hace al generar y no al
     * recalcular porque es cuando el envío se da por bueno: aprender de una
     * prueba a medias dejaría un peso que nadie ha confirmado.
     *
     * Los excels ya están hechos: si guardar falla, se dice y el envío sale
     * igual, que es lo que importa ahora.
     */
    private List<String> aprenderPesos() {
        // «CON TEXTO» es de pruebas: sus pesos no son de ningún envío real y
        // no pueden quedarse en el catálogo.
        if (envioEnCurso.isDePrueba()) {
            return List.of();
        }
        List<List<CajaData>> cajasPorDestino = new ArrayList<>();
        for (EnvioImportado.DestinoImportado destino : envioEnCurso.getImportado().getDestinos()) {
            cajasPorDestino.add(destino.getDestino().getCajas());
        }
        try {
            return aprendizajePesos.aprender(envioEnCurso.getCabecera().getClaveCliente(), cajasPorDestino);
        } catch (RuntimeException e) {
            return List.of("No se ha podido guardar el peso de los artículos en el catálogo: "
                    + e.getMessage());
        }
    }

    /**
     * Etiquetas de caja del envío, generadas junto con los packing lists: ya
     * no hay un paso intermedio que pida archivos, porque el único que hacía
     * falta —el excel de pedido del cliente— se sube en la pantalla de entrada.
     *
     * Nada de esto bloquea el envío: un archivo que falte o un fallo del
     * generador dejan un aviso y las etiquetas sin generar, con los packing
     * lists ya hechos intactos. Un campo requerido que NO sea el excel de
     * pedido hoy no lo puede aportar nadie (ningún generador declara otro);
     * si algún día aparece, el usuario verá qué falta en vez de nada.
     */
    private void generarEtiquetasDelEnvio() {
        envioEnCurso.getEtiquetas().clear();
        envioEnCurso.getAvisosEtiquetas().clear();
        GeneradorEtiquetasCliente generadorEtiquetas = generadorEtiquetasDelEnvio().orElse(null);
        if (generadorEtiquetas == null) {
            return;
        }
        List<CampoEtiquetas> campos = generadorEtiquetas.camposRequeridos(destinosDelEnvio());
        Map<String, byte[]> archivos = new LinkedHashMap<>();
        for (CampoEtiquetas campo : campos) {
            byte[] contenido = campo.esPedidoCliente()
                    ? envioEnCurso.getExcelPedidoCliente() : null;
            if (contenido == null) {
                envioEnCurso.getAvisosEtiquetas().add(AvisoEtiqueta.deFichero(
                        "Falta el " + campo.titulo(),
                        "No se generan las etiquetas de caja"));
            } else {
                archivos.put(campo.nombre(), contenido);
            }
        }
        if (archivos.size() < campos.size()) {
            return;
        }
        try {
            ResultadoEtiquetas resultado = generadorEtiquetas.generar(
                    envioEnCurso.getImportado().getDestinos(), envioEnCurso.getCabecera(), archivos);
            envioEnCurso.getEtiquetas().addAll(resultado.getExcels());
            envioEnCurso.getAvisosEtiquetas().addAll(resultado.getDetalle());
        } catch (IOException | RuntimeException e) {
            envioEnCurso.getAvisosEtiquetas().add(AvisoEtiqueta.deFichero(
                    "No se pudieron generar las etiquetas de caja: " + e.getMessage(), null));
        }
    }

    // --- Paso 3: resultados y descargas ---

    @GetMapping("/resultados")
    public String resultados(Model model, RedirectAttributes redirect) {
        if (envioEnCurso.estaVacio()) {
            return sinEnvio(redirect);
        }
        if (envioEnCurso.getExcels().isEmpty()) {
            return "redirect:/revision";
        }
        model.addAttribute("excels", envioEnCurso.getExcels());
        model.addAttribute("avisosGeneracion", envioEnCurso.getAvisosGeneracion());
        model.addAttribute("cabecera", envioEnCurso.getCabecera());
        // Cada destinación lleva su factura: la ficha las enseña todas.
        model.addAttribute("facturas", String.join(" · ", facturasDelEnvio()));
        model.addAttribute("volcadoErp", envioEnCurso.getVolcadoErp());
        model.addAttribute("etiquetas", envioEnCurso.getEtiquetas());
        // Agrupados por destinación: el generador emite un aviso por caja y
        // leerlos así, uno a uno, tapa los que de verdad hay que atender.
        model.addAttribute("avisosEtiquetas",
                AgrupadorAvisosEtiquetas.agrupar(envioEnCurso.getAvisosEtiquetas()));
        // Ya no hay pantalla que confirme qué excel de pedido se subió, así
        // que la tarjeta de etiquetas nombra el que las ha generado.
        model.addAttribute("nombrePedidoCliente", envioEnCurso.getNombreExcelPedidoCliente());
        model.addAttribute("hayGeneradorEtiquetas", generadorEtiquetasDelEnvio().isPresent());
        return "resultados";
    }

    @GetMapping("/descargar/{nombreFichero}")
    public ResponseEntity<byte[]> descargar(@PathVariable String nombreFichero) {
        return envioEnCurso.getExcels().stream()
                .filter(excel -> excel.getNombreFichero().equals(nombreFichero))
                .findFirst()
                .map(excel -> ResponseEntity.ok()
                        .contentType(TIPO_XLSX)
                        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition
                                .attachment().filename(excel.getNombreFichero()).build().toString())
                        .body(excel.getContenido()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/descargar-todo")
    public ResponseEntity<byte[]> descargarTodo() throws IOException {
        if (envioEnCurso.estaVacio() || envioEnCurso.getExcels().isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(salida)) {
            for (ExcelGenerado excel : envioEnCurso.getExcels()) {
                zip.putNextEntry(new ZipEntry(excel.getNombreFichero()));
                zip.write(excel.getContenido());
                zip.closeEntry();
            }
        }
        // Con las facturas del envío (una por destinación, sin repetir) o, si
        // no hay ninguna, con el cliente: "PKL_null.zip" no se encuentra luego.
        List<String> facturas = facturasDelEnvio();
        String nombreZip = ("PKL_" + (facturas.isEmpty()
                ? envioEnCurso.getCabecera().getClaveCliente()
                : String.join("_", facturas)) + ".zip")
                .replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition
                        .attachment().filename(nombreZip).build().toString())
                .body(salida.toByteArray());
    }

    @GetMapping("/descargar-volcado-erp")
    public ResponseEntity<byte[]> descargarVolcadoErp() throws IOException {
        VolcadoErpData volcado = envioEnCurso.getVolcadoErp();
        if (envioEnCurso.estaVacio() || volcado == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(TIPO_XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition
                        .attachment().filename(volcado.getNombreFichero()).build().toString())
                .body(constructorVolcado.generar(volcado));
    }

    @GetMapping("/descargar-etiquetas/{nombreFichero}")
    public ResponseEntity<byte[]> descargarEtiquetas(@PathVariable String nombreFichero) {
        return envioEnCurso.getEtiquetas().stream()
                .filter(excel -> excel.getNombreFichero().equals(nombreFichero))
                .findFirst()
                .map(excel -> ResponseEntity.ok()
                        .contentType(TIPO_XLSX)
                        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition
                                .attachment().filename(excel.getNombreFichero()).build().toString())
                        .body(excel.getContenido()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/nuevo")
    public String nuevo() {
        envioEnCurso.reiniciar();
        return "redirect:/packing-list";
    }

    // --- Internos ---

    /** Imágenes realmente subidas: el input file manda una entrada vacía si no eliges nada. */
    private static List<MultipartFile> imagenesDe(EnvioForm form) {
        if (form.getImagenes() == null) {
            return List.of();
        }
        return form.getImagenes().stream()
                .filter(imagen -> imagen != null && !imagen.isEmpty())
                .toList();
    }

    private static List<ClaudeEnvioExtractionService.Adjunto> aAdjuntos(
            List<MultipartFile> ficheros) throws IOException {
        List<ClaudeEnvioExtractionService.Adjunto> adjuntos = new ArrayList<>();
        for (MultipartFile fichero : ficheros) {
            adjuntos.add(new ClaudeEnvioExtractionService.Adjunto(
                    fichero.getContentType(), fichero.getBytes()));
        }
        return adjuntos;
    }

    private Optional<GeneradorEtiquetasCliente> generadorEtiquetasDelEnvio() {
        return etiquetasService.generadorPara(envioEnCurso.getCabecera().getClaveCliente());
    }

    private List<DestinoData> destinosDelEnvio() {
        return envioEnCurso.getImportado().getDestinos().stream()
                .map(EnvioImportado.DestinoImportado::getDestino)
                .toList();
    }

    /**
     * Las facturas del envío, una por destinación y sin repetir, en el orden
     * de las destinaciones. Lo que es del envío entero y no de una destinación
     * —el ZIP, el volcado ERP, la ficha de resultados— se nombra con todas.
     */
    private List<String> facturasDelEnvio() {
        DatosEnvio cabecera = envioEnCurso.getCabecera();
        return destinosDelEnvio().stream()
                .map(cabecera::facturaPara)
                .filter(PackingListController::tieneTexto)
                .map(String::trim)
                .distinct()
                .toList();
    }

    private String sinEnvio(RedirectAttributes redirect) {
        redirect.addFlashAttribute("mensaje", "No hay ningún envío en curso: empieza pegando el JSON.");
        return "redirect:/packing-list";
    }

    /**
     * Catálogo de clientes para el desplegable y su configuración (tipo de
     * plantilla, placeholder de temporada) para el JS de la pantalla de
     * entrada, que ajusta los campos visibles al cambiar de cliente.
     */
    /** Los atributos de la pantalla de entrada, los mismos vengan de donde vengan. */
    private void anadirAtributosDeClientes(Model model) {
        atributosEntrada.anadir(model);
    }

    /**
     * Aplica lo editado a mano sobre las CajaData de la sesión y re-ejecuta la
     * inferencia: un peso añadido a mano (neto o bruto) puede desbloquear el
     * resto de su referencia, y corregir un tamaño de caja cambia la tara con
     * la que se infiere (la inferencia solo rellena nulls, nunca pisa un valor
     * manual). La caja se localiza por su POSICIÓN en la destinación, no por su
     * número, que puede repetirse (caja mixta con dos colores).
     *
     * Una entrada del formulario puede apuntar a VARIAS cajas: las filas
     * compactadas ("4-8") llevan un valor para todo su tramo. Aplicarlo a todas
     * es imprescindible aunque ya coincidieran al agruparse — si no, el grupo
     * se partiría en el siguiente render y el usuario vería la caja 4 con el
     * valor nuevo y las 5-8 con el viejo.
     *
     * Un campo que llega vacío significa "no tocar": permite corregir cualquier
     * dato mal leído sin obligar a reescribir la fila entera.
     */
    private void aplicarEdicionesYReinferir(RevisionForm form) {
        List<EnvioImportado.DestinoImportado> destinos = envioEnCurso.getImportado().getDestinos();
        // Cabecera de la destinación (factura y Livraison code): vacío = "no
        // tocar", igual que en las cajas, así que no se puede borrar sin querer.
        for (RevisionForm.DestinoEditado edicion : form.getDestinos()) {
            if (edicion == null || edicion.getIndiceDestino() < 0
                    || edicion.getIndiceDestino() >= destinos.size()) {
                continue;
            }
            DestinoData destino = destinos.get(edicion.getIndiceDestino()).getDestino();
            if (tieneTexto(edicion.getNumeroFactura())) {
                destino.setNumeroFactura(edicion.getNumeroFactura().trim());
            }
            if (tieneTexto(edicion.getLivraisonCode())) {
                destino.getCajas()
                        .forEach(caja -> caja.setLivraisonCode(edicion.getLivraisonCode().trim()));
            }
        }
        // Antes que las cajas: el peso va al palet que la fila ENSEÑABA, y
        // así da igual que en el mismo envío se le cambie el palet a la fila.
        aplicarPesosDePalet(form.getPalets(), destinos);
        for (RevisionForm.CajaEditada edicion : form.getCajas()) {
            if (edicion == null || edicion.getIndiceDestino() < 0
                    || edicion.getIndiceDestino() >= destinos.size()) {
                continue;
            }
            List<CajaData> cajas = destinos.get(edicion.getIndiceDestino()).getDestino().getCajas();
            for (Integer indice : edicion.getIndicesCaja()) {
                if (indice == null || indice < 0 || indice >= cajas.size()) {
                    continue;
                }
                aplicarA(cajas.get(indice), edicion);
            }
        }
        destinos.forEach(destino -> heredarPaletDelMismoBulto(destino.getDestino().getCajas()));
        reinferirTodoElEnvio();
        recalcularCajasSinPalet();
    }

    /**
     * Una línea sin palet que comparte número de caja con otra que sí lo tiene
     * toma el suyo: es el mismo cartón y va en el mismo palet. Es lo que pasa
     * cuando se teclea la caja de un artículo que llegó sin número
     * ({@link CajaData#SIN_NUMERO_CAJA}): sin esto, después de poner la caja
     * habría que poner además el palet, que ya se sabe.
     */
    private static void heredarPaletDelMismoBulto(List<CajaData> cajas) {
        for (CajaData caja : cajas) {
            if (caja.getNumeroPalet() != null || caja.getNumeroCaja() == CajaData.SIN_NUMERO_CAJA) {
                continue;
            }
            cajas.stream()
                    .filter(otra -> otra.getNumeroCaja() == caja.getNumeroCaja())
                    .map(CajaData::getNumeroPalet)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .ifPresent(caja::setNumeroPalet);
        }
    }

    private static void aplicarA(CajaData caja, RevisionForm.CajaEditada edicion) {
        if (edicion.getNumeroCaja() != null) {
            caja.setNumeroCaja(edicion.getNumeroCaja());
        }
        if (tieneTexto(edicion.getReferencia())) {
            caja.setReferencia(edicion.getReferencia().trim());
        }
        if (tieneTexto(edicion.getCodigoColor())) {
            caja.setCodigoColor(edicion.getCodigoColor().trim().toUpperCase(Locale.ROOT));
        }
        if (tieneTexto(edicion.getNumeroPedido())) {
            caja.setNumeroPedido(edicion.getNumeroPedido().trim());
        }
        if (tieneTexto(edicion.getTalla())) {
            caja.setTalla(edicion.getTalla().trim());
        }
        if (tieneTexto(edicion.getTamanoCaja())) {
            caja.setTamanoCaja(edicion.getTamanoCaja().trim());
        }
        if (edicion.getCantidad() != null) {
            caja.setCantidad(edicion.getCantidad());
        }
        if (edicion.getNumeroPalet() != null) {
            caja.setNumeroPalet(edicion.getNumeroPalet());
        }
        aplicarPesos(caja, edicion.getPesoNetoKg(), edicion.getPesoBrutoKg());
    }

    /**
     * Los pesos de una caja. El formulario devuelve SIEMPRE los que enseñaba,
     * también los calculados, así que un valor igual al que ya tenía no es
     * una edición: lo que vino del catálogo sigue siendo del catálogo (y gris)
     * y lo inferido se sigue recalculando. Solo un número distinto es un peso
     * que alguien ha tecleado, y la caja pasa a medida.
     *
     * Si cambia uno solo de los dos, el otro se deja en blanco para que la
     * inferencia lo vuelva a sacar del nuevo (bruto − tara o neto + tara): si
     * no, un neto viejo se quedaría al lado de un bruto nuevo, y el peso que
     * se aprende al generar saldría del viejo.
     */
    private static void aplicarPesos(CajaData caja, Double neto, Double bruto) {
        boolean cambiaNeto = neto != null && !mismoPeso(neto, caja.getPesoNetoKg());
        boolean cambiaBruto = bruto != null && !mismoPeso(bruto, caja.getPesoBrutoKg());
        if (!cambiaNeto && !cambiaBruto) {
            return;
        }
        caja.setPesoNetoKg(cambiaNeto ? neto : null);
        caja.setPesoBrutoKg(cambiaBruto ? bruto : null);
        caja.setOrigenPeso(OrigenPeso.MEDIDO);
    }

    /** A los dos decimales que admite la pantalla. */
    private static boolean mismoPeso(double tecleado, Double actual) {
        return actual != null && Math.round(tecleado * 100) == Math.round(actual * 100);
    }

    private static boolean tieneTexto(String valor) {
        return valor != null && !valor.isBlank();
    }

    /**
     * Aplica lo tecleado en la columna "Palet (Kg)" a la tara de su palet.
     *
     * Varias filas enseñan el mismo palet (todas las de sus cajas), y la
     * pantalla las mantiene iguales al teclear en una. Pero si eso falla —sin
     * JavaScript, por ejemplo— llegan el valor nuevo en una fila y el viejo en
     * las demás, y quedarse con el último pisaría el cambio. Por eso manda el
     * PRIMER valor que difiere de la tara que el palet ya tenía: el viejo no
     * difiere de sí mismo, así que el único que puede cambiarla es el nuevo.
     *
     * Vacío significa "no tocar", como en el resto de la pantalla. Un palet
     * que la distribución no traía (un número tecleado a mano en la columna
     * PALET) se da de alta al ponerle peso: si no, el peso tecleado no iría a
     * ningún sitio.
     */
    private static void aplicarPesosDePalet(List<RevisionForm.PaletEditado> ediciones,
                                            List<EnvioImportado.DestinoImportado> destinos) {
        Set<String> yaCambiados = new HashSet<>();
        for (RevisionForm.PaletEditado edicion : ediciones) {
            if (edicion == null || edicion.getPesoKg() == null || edicion.getPesoKg() < 0
                    || CajaData.vaSuelta(edicion.getNumeroPalet())
                    || edicion.getIndiceDestino() < 0
                    || edicion.getIndiceDestino() >= destinos.size()) {
                continue;
            }
            EnvioImportado.DestinoImportado destino = destinos.get(edicion.getIndiceDestino());
            int numero = edicion.getNumeroPalet();
            Optional<PaletData> existente = destino.getPalets().stream()
                    .filter(palet -> palet.getNumeroPalet() == numero)
                    .findFirst();
            Double actual = existente.map(PaletData::getTara).orElse(null);
            if (edicion.getPesoKg().equals(actual)
                    || !yaCambiados.add(edicion.getIndiceDestino() + "|" + numero)) {
                continue;
            }
            existente.orElseGet(() -> altaDePalet(destino, numero)).setTara(edicion.getPesoKg());
        }
    }

    /**
     * Un palet que no venía en la distribución. Su rango se lee de las cajas
     * que lo llevan, como hacen las etiquetas: el del PaletData solo es el
     * del envío original.
     */
    private static PaletData altaDePalet(EnvioImportado.DestinoImportado destino, int numero) {
        PaletData palet = new PaletData();
        palet.setDestino(destino.getDestino().getNombreDestino());
        palet.setNumeroPalet(numero);
        List<Integer> suyas = destino.getDestino().getCajas().stream()
                .filter(caja -> Integer.valueOf(numero).equals(caja.getNumeroPalet()))
                .map(CajaData::getNumeroCaja)
                .toList();
        palet.setCajaInicio(suyas.stream().min(Integer::compare).orElse(0));
        palet.setCajaFin(suyas.stream().max(Integer::compare).orElse(0));
        destino.getPalets().add(palet);
        return palet;
    }

    /**
     * Rehace la lista de cajas sin palet leyendo el dato real, en vez de volver
     * a ejecutar el PaletAssignmentService: sus rangos son los del JSON de
     * entrada y machacarían el palet que el usuario acaba de teclear a mano.
     */
    private void recalcularCajasSinPalet() {
        envioEnCurso.getCajasSinPalet().clear();
        for (EnvioImportado.DestinoImportado destino : envioEnCurso.getImportado().getDestinos()) {
            destino.getDestino().getCajas().stream()
                    .filter(caja -> caja.getNumeroPalet() == null)
                    .forEach(envioEnCurso.getCajasSinPalet()::add);
        }
    }

    /**
     * Re-ejecuta la inferencia de pesos sobre TODAS las cajas del envío a la
     * vez (todas las destinaciones juntas), no destinación por destinación: el
     * peso neto por unidad es propiedad de la referencia (el producto), así que
     * un peso tecleado en una caja de un modelo debe completar ese mismo modelo
     * esté en el palet o la destinación que esté, no solo en la suya.
     */
    private void reinferirTodoElEnvio() {
        preparacion.reinferir(envioEnCurso);
    }

    /**
     * El peso es de la caja física entera (un bulto = un numeroCaja) y solo lo
     * lleva su primera línea, la "líder": es la única con campos de peso
     * editables. Las demás líneas de la caja —otras tallas, colores o
     * referencias del mismo bulto— comparten ese peso y no se editan por
     * separado. Quien decide eso, y qué cajas se compactan en una sola fila,
     * es {@link AgrupadorFilasRevision}.
     */
    private List<DestinoVista> montarVistaDestinos() {
        List<DestinoVista> vista = new ArrayList<>();
        int indiceGlobal = 0;
        List<EnvioImportado.DestinoImportado> destinos = envioEnCurso.getImportado().getDestinos();
        for (int i = 0; i < destinos.size(); i++) {
            List<CajaData> cajas = destinos.get(i).getDestino().getCajas();
            List<FilaCaja> filas = AgrupadorFilasRevision.agrupar(
                    cajas, indiceGlobal, envioEnCurso.filasDesplegadasDe(i));
            // El índice global nombra los inputs y es único en toda la página:
            // la siguiente destinación arranca donde acabó esta.
            indiceGlobal += filas.size();
            // El Livraison code es de la destinación entera: todas sus cajas
            // llevan el mismo, así que basta con mirar la primera.
            String livraisonCode = cajas.isEmpty() ? null : cajas.get(0).getLivraisonCode();
            String nombre = destinos.get(i).getDestino().getNombreDestino();
            vista.add(new DestinoVista(i, nombre, bloquesPorHija(filas, cajas, nombre),
                    contarCajasFisicas(cajas), livraisonCode,
                    envioEnCurso.getCabecera().facturaPara(destinos.get(i).getDestino()),
                    taraPorPalet(destinos.get(i).getPalets())));
        }
        return vista;
    }

    /** Las taras tecleadas de los palets de una destinación, por número de palet. */
    private static Map<Integer, Double> taraPorPalet(List<PaletData> palets) {
        Map<Integer, Double> taras = new HashMap<>();
        for (PaletData palet : palets) {
            if (palet.getTara() != null) {
                taras.putIfAbsent(palet.getNumeroPalet(), palet.getTara());
            }
        }
        return taras;
    }

    /**
     * Reparte las filas de una destinación entre sus destinaciones HIJAS, en
     * el orden en que aparecen.
     *
     * La hija de una caja es su canal, que es donde sobrevive después de que
     * {@code ResolutorDestinosPadre} la funda con sus hermanas; una caja que
     * va al padre directamente no lleva canal y se queda con el nombre de la
     * destinación. Un cliente sin hijas sale con un bloque único, que es la
     * tabla de siempre.
     *
     * Se reparte DESPUÉS de compactar y no antes: los índices de una fila son
     * posiciones dentro de la lista de la destinación entera, y agrupar sobre
     * sublistas los desplazaría —lo tecleado acabaría en la caja de al lado—.
     * Que un tramo compactado no cruce dos hijas lo garantiza
     * {@code AgrupadorFilasRevision}, que parte el grupo al cambiar el canal.
     */
    private static List<DestinoVista.Bloque> bloquesPorHija(List<FilaCaja> filas,
                                                            List<CajaData> cajas, String nombre) {
        Map<String, List<FilaCaja>> porHija = new LinkedHashMap<>();
        for (FilaCaja fila : filas) {
            String canal = fila.caja().getCanal();
            String hija = canal == null || canal.isBlank() ? nombre : canal.trim();
            porHija.computeIfAbsent(hija, clave -> new ArrayList<>()).add(fila);
        }
        List<DestinoVista.Bloque> bloques = new ArrayList<>();
        porHija.forEach((hija, suyas) -> bloques.add(
                new DestinoVista.Bloque(hija, suyas, contarCajasFisicasDe(suyas, cajas))));
        return bloques;
    }

    /**
     * Los bultos de un bloque: números de caja DISTINTOS entre las cajas que
     * representan sus filas. Ni las filas ni sus índices valen para contarlos,
     * porque una fila compactada vale por varias cajas y un bulto mixto ocupa
     * varias líneas sin dejar de ser un bulto.
     */
    private static int contarCajasFisicasDe(List<FilaCaja> filas, List<CajaData> cajas) {
        return (int) filas.stream()
                .flatMap(fila -> fila.indicesEnDestino().stream())
                .map(indice -> cajas.get(indice).getNumeroCaja())
                .distinct()
                .count();
    }

    /** Bultos reales de la destinación: las filas ya no los cuentan (van compactadas). */
    private static int contarCajasFisicas(List<CajaData> cajas) {
        return (int) cajas.stream().map(CajaData::getNumeroCaja).distinct().count();
    }
}
