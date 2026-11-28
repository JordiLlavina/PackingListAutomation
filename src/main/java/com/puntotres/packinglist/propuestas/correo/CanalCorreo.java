package com.puntotres.packinglist.propuestas.correo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.service.Usuarios;
import com.puntotres.packinglist.propuestas.EntradaProcesada;
import com.puntotres.packinglist.propuestas.PalabraClave;
import com.puntotres.packinglist.propuestas.Propuestas;
import com.puntotres.packinglist.propuestas.Propuestas.NuevaEntrada;
import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.TiposPropuesta;
import com.puntotres.packinglist.propuestas.correo.Buzon.Carpeta;
import com.puntotres.packinglist.propuestas.correo.SeparadorReenvio.Partes;
import com.puntotres.packinglist.propuestas.persistence.CanalEntrada;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuesta;
import com.puntotres.packinglist.propuestas.persistence.EntradaPropuestaRepository;
import com.puntotres.packinglist.propuestas.persistence.EstadoEntrada;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIa;
import com.puntotres.packinglist.propuestas.persistence.PropuestaIaRepository;
import com.puntotres.packinglist.propuestas.tipo.AvisoPropuesta;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * El canal de correo del centro de propuestas: cada minuto mira el buzón
 * reservado y convierte cada correo reenviado en una entrada. Corre dentro del
 * mismo programa, que es quien sale a preguntar: no hay nada que entre al
 * servidor desde fuera.
 *
 * Por cada correo de la bandeja de entrada:
 * <ol>
 * <li><b>Remitente</b>: solo se acepta el de un usuario activo de despacho o
 * admin con ese correo ({@link Usuarios#remitentePermitido}). Si no pasa, el
 * correo va a {@code Rechazados}, se apunta en el log y <b>no se contesta, no
 * se guarda ni se llama a la IA</b>.</li>
 * <li><b>Lo que escribió quien reenvía</b> ({@link SeparadorReenvio}): si su
 * primera línea es la palabra clave de un tipo, fija el tipo y el resto es su
 * indicación; si no, todo lo escrito es indicación y clasifica la IA.</li>
 * <li>Se <b>guarda</b> la entrada y <b>después</b> se mueve el correo a
 * {@code Procesados}. Si el programa cae entre las dos cosas, la vuelta
 * siguiente encuentra el mismo correo, la entrada ya existe (su
 * identificador de mensaje es único) y solo se mueve.</li>
 * </ol>
 * Al terminar de leerse la entrada, se <b>contesta al remitente</b> con lo que
 * se ha entendido. La respuesta no gasta IA, va solo a la dirección ya
 * validada (nunca a otra que aparezca en el correo) y se manda una sola vez.
 *
 * <b>Accesorio</b>: sin buzón configurado no hace nada y la pantalla lo dice;
 * un fallo al hablar con Microsoft va al log y a {@link #estado()}, y nunca
 * lanza —una excepción en una tarea programada pararía las vueltas siguientes—.
 */
@Service
public class CanalCorreo {

    private static final Logger LOG = LoggerFactory.getLogger(CanalCorreo.class);

    private final Buzon buzon;
    private final Propuestas propuestas;
    private final TiposPropuesta tipos;
    private final Usuarios usuarios;
    private final PropuestasProperties props;
    private final EntradaPropuestaRepository entradas;
    private final PropuestaIaRepository lasPropuestas;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaccion;

    private volatile LocalDateTime ultimoSondeoBueno;
    private volatile String fallo;

    public CanalCorreo(Buzon buzon, Propuestas propuestas, TiposPropuesta tipos, Usuarios usuarios,
                       PropuestasProperties props, EntradaPropuestaRepository entradas,
                       PropuestaIaRepository lasPropuestas, ObjectMapper mapper,
                       PlatformTransactionManager transacciones) {
        this.buzon = buzon;
        this.propuestas = propuestas;
        this.tipos = tipos;
        this.usuarios = usuarios;
        this.props = props;
        this.entradas = entradas;
        this.lasPropuestas = lasPropuestas;
        this.mapper = mapper;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /**
     * La vuelta programada. Con {@code propuestas.correo.activo: false} (el
     * perfil de los tests) o sin buzón no hace nada.
     */
    @Scheduled(fixedDelayString = "${propuestas.correo.cada-ms:60000}",
            initialDelayString = "${propuestas.correo.cada-ms:60000}")
    public void tarea() {
        if (props.getCorreo().isActivo() && buzon.disponible()) {
            sondear();
        }
    }

    /** Mira el buzón una vez. No lanza nunca: lo que falle queda en {@link #estado()}. */
    public void sondear() {
        List<CorreoRecibido> correos;
        try {
            correos = buzon.pendientes();
        } catch (RuntimeException e) {
            apuntarFallo("no se ha podido leer el buzón", e);
            return;
        }
        boolean todoBien = true;
        for (CorreoRecibido correo : correos) {
            try {
                tratar(correo);
            } catch (RuntimeException e) {
                todoBien = false;
                apuntarFallo("no se ha podido tratar el correo «" + correo.asunto() + "»", e);
            }
        }
        if (todoBien) {
            ultimoSondeoBueno = LocalDateTime.now();
            fallo = null;
        }
    }

    /** Cómo va el canal, para la línea de la bandeja. */
    public EstadoBuzon estado() {
        return new EstadoBuzon(buzon.disponible(), props.getCorreo().getDireccion(), ultimoSondeoBueno, fallo);
    }

    private void tratar(CorreoRecibido correo) {
        Optional<Usuario> remitente = usuarios.remitentePermitido(correo.deCorreo());
        if (remitente.isEmpty()) {
            LOG.warn("Correo rechazado en el buzón de propuestas: el remitente {} no es un usuario activo de "
                    + "despacho o admin (asunto: {})", correo.deCorreo(), correo.asunto());
            buzon.mover(correo.id(), Carpeta.RECHAZADOS);
            return;
        }
        String para = remitente.get().getCorreo();
        // Los adjuntos, solo ahora que se sabe que el remitente puede reenviar: de quien no puede no se baja nada.
        AdjuntosCorreo ficheros = buzon.adjuntos(correo.id());
        if (!ficheros.demasiadoGrandes().isEmpty()) {
            noRecibido(correo, para, String.join(", ", ficheros.demasiadoGrandes()) + " pesa más de "
                    + Propuestas.MAX_BYTES_ADJUNTO / (1024 * 1024) + " MB.");
            return;
        }
        Partes partes = SeparadorReenvio.separar(correo.cuerpo(), correo.cuerpoPropio());
        String instruccion = partes.instruccion();
        String tipoPedido = null;
        if (partes.fiable()) {
            Optional<TipoPropuesta> porPalabra = tipos.porPalabraClave(PalabraClave.primeraLinea(instruccion));
            if (porPalabra.isPresent()) {
                tipoPedido = porPalabra.get().clave();
                instruccion = PalabraClave.resto(instruccion);
            }
        }
        try {
            propuestas.recibir(new NuevaEntrada(CanalEntrada.CORREO,
                    correo.idMensaje() == null || correo.idMensaje().isBlank() ? correo.id() : correo.idMensaje(),
                    remitente.get().getNombre(), para, correo.asunto(), partes.material(), instruccion, tipoPedido,
                    ficheros.adjuntos()));
        } catch (IllegalArgumentException noSeAdmite) {
            noRecibido(correo, para, noSeAdmite.getMessage());
            return;
        }
        buzon.mover(correo.id(), Carpeta.PROCESADOS);
    }

    /**
     * Un correo de alguien que sí puede reenviar, pero que no se puede
     * recibir (un adjunto demasiado grande, demasiados ficheros, vacío): se le
     * dice por qué. <b>Primero se mueve y después se contesta</b>: aquí no hay
     * entrada donde apuntar que ya se contestó, así que si el correo no se
     * pudiera sacar de la bandeja, la vuelta siguiente lo volvería a
     * contestar, una vez por minuto.
     */
    private void noRecibido(CorreoRecibido correo, String para, String motivo) {
        buzon.mover(correo.id(), Carpeta.PROCESADOS);
        buzon.enviar(para, "Re: " + asunto(correo), "No he podido recibir «" + asunto(correo) + "»: " + motivo
                + " No se ha guardado nada.");
    }

    /**
     * Una entrada ha terminado de leerse: si vino por correo, se contesta a
     * quien la reenvió con lo que se ha entendido (o con el error). Corre en
     * el hilo de las propuestas, sin transacción abierta mientras se habla con
     * el buzón. No lanza: un fallo aquí no puede parar ese hilo.
     */
    @EventListener
    public void alTerminar(EntradaProcesada evento) {
        try {
            if (!buzon.disponible()) {
                return;
            }
            EntradaPropuesta entrada = entradas.findById(evento.entradaId()).orElse(null);
            if (entrada == null || entrada.getCanal() != CanalEntrada.CORREO || entrada.getRespondida() != null) {
                return;
            }
            // Solo se contesta al remitente validado, y solo si lo sigue siendo.
            Optional<Usuario> remitente = usuarios.remitentePermitido(entrada.getSolicitanteCorreo());
            if (remitente.isEmpty()) {
                return;
            }
            buzon.enviar(remitente.get().getCorreo(), "Re: " + (entrada.getAsunto() == null ? "tu correo"
                    : entrada.getAsunto()), respuesta(entrada));
            transaccion.executeWithoutResult(estado -> entradas.findById(entrada.getId())
                    .ifPresent(EntradaPropuesta::marcarRespondida));
        } catch (RuntimeException e) {
            apuntarFallo("no se ha podido contestar al remitente", e);
        }
    }

    /** Qué se ha entendido, en texto plano y sin enlace: desde fuera de la oficina no abriría. */
    String respuesta(EntradaPropuesta entrada) {
        String asunto = entrada.getAsunto() == null ? "tu correo" : entrada.getAsunto();
        StringBuilder texto = new StringBuilder();
        if (entrada.getEstado() == EstadoEntrada.ERROR) {
            texto.append("No he podido leer «").append(asunto).append("»: ").append(entrada.getError()).append("\n\n")
                    .append("Se ha quedado guardado en la pantalla de Propuestas de la IA, con un botón para "
                            + "reintentarlo.");
            return texto.toString();
        }
        List<PropuestaIa> suyas = lasPropuestas.findByEntradaIdOrderById(entrada.getId());
        texto.append("He recibido «").append(asunto).append("». Esto es lo que he entendido:\n\n");
        for (PropuestaIa propuesta : suyas) {
            String tipo = tipos.porClave(propuesta.getTipo()).map(TipoPropuesta::nombre).orElse("Sin clasificar");
            long aRevisar = avisos(propuesta.getAvisos()).stream().filter(AvisoPropuesta::revisar).count();
            texto.append("- ").append(tipo).append(": ").append(propuesta.getTitulo());
            if (aRevisar > 0) {
                texto.append(" (").append(aRevisar).append(aRevisar == 1 ? " aviso que pide" : " avisos que piden")
                        .append(" revisar)");
            }
            texto.append('\n');
        }
        for (String aviso : frases(entrada.getAvisos())) {
            texto.append("\nAviso: ").append(aviso);
        }
        texto.append(suyas.size() == 1
                ? "\nEstá pendiente de aceptar en la pantalla de Propuestas de la IA. No se ha guardado nada todavía."
                : "\nEstán pendientes de aceptar en la pantalla de Propuestas de la IA. No se ha guardado nada todavía.");
        return texto.toString();
    }

    private void apuntarFallo(String que, RuntimeException causa) {
        String motivo = causa.getMessage() == null || causa.getMessage().isBlank() ? causa.getClass().getSimpleName()
                : causa.getMessage();
        fallo = que + " (" + motivo + ")";
        if (causa instanceof BuzonFallido) {
            // Un fallo del buzón ya trae su explicación: la traza no añade nada.
            LOG.warn("Buzón de propuestas: {}", fallo);
        } else {
            LOG.warn("Buzón de propuestas: {}", fallo, causa);
        }
    }

    private static String asunto(CorreoRecibido correo) {
        return correo.asunto() == null || correo.asunto().isBlank() ? "tu correo" : correo.asunto().strip();
    }

    private List<AvisoPropuesta> avisos(String json) {
        try {
            return json == null || json.isBlank() ? List.of()
                    : mapper.readValue(json, new TypeReference<List<AvisoPropuesta>>() { });
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private List<String> frases(String json) {
        try {
            return json == null || json.isBlank() ? List.of()
                    : mapper.readValue(json, new TypeReference<List<String>>() { });
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }
}
