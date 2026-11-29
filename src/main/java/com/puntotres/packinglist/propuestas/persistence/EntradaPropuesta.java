package com.puntotres.packinglist.propuestas.persistence;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Lo que llegó al centro de propuestas, tal cual: un correo reenviado o unos
 * ficheros soltados en la pantalla, con el texto que los acompañaba. Se guarda
 * antes de llamar a la IA, para que nada se pierda si la lectura falla, y no
 * se borra al aceptar o descartar sus propuestas: es el historial.
 *
 * {@code idMensaje} es el identificador del correo y es único en la base: es
 * lo que impide leer dos veces el mismo. En los demás canales va nulo.
 */
@Entity
@Table(name = "entrada_propuesta")
public class EntradaPropuesta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", length = 20, nullable = false)
    private CanalEntrada canal;

    @Column(name = "id_mensaje", length = 500)
    private String idMensaje;

    @Column(name = "solicitante_nombre", length = 200)
    private String solicitanteNombre;

    @Column(name = "solicitante_correo", length = 200)
    private String solicitanteCorreo;

    @Column(name = "asunto", length = 500)
    private String asunto;

    @Column(name = "texto")
    private String texto;

    /** Lo que la persona escribió encima del reenvío (o en la caja de la pantalla): una indicación suya, no material. */
    @Column(name = "instruccion")
    private String instruccion;

    /** El tipo fijado por palabra clave o desplegable; nulo si lo decide la IA. */
    @Column(name = "tipo_pedido", length = 40)
    private String tipoPedido;

    @Column(name = "recibida", nullable = false)
    private LocalDateTime recibida;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoEntrada estado;

    @Column(name = "error")
    private String error;

    @Column(name = "intentos", nullable = false)
    private int intentos;

    /** JSON con una lista de frases: lo que no se ha leído y por qué. */
    @Column(name = "avisos")
    private String avisos;

    /** Cuándo se contestó por correo a quien la reenvió; null si no se ha contestado (o no vino por correo). */
    @Column(name = "respondida")
    private LocalDateTime respondida;

    /** El usuario de la app de modelos que la mandó, si se sabe: el remitente validado o el dueño del token. */
    @Column(name = "solicitante_id")
    private Long solicitanteId;

    /** Pidió con su frase clave que se enviara sin pasar por la bandeja. */
    @Column(nullable = false)
    private boolean directa;

    protected EntradaPropuesta() {
        // Constructor para JPA.
    }

    public EntradaPropuesta(CanalEntrada canal, String idMensaje, String solicitanteNombre, String solicitanteCorreo,
                            String asunto, String texto, String instruccion, String tipoPedido) {
        this.canal = canal;
        this.idMensaje = idMensaje;
        this.solicitanteNombre = solicitanteNombre;
        this.solicitanteCorreo = solicitanteCorreo;
        this.asunto = asunto;
        this.texto = texto;
        this.instruccion = instruccion;
        this.tipoPedido = tipoPedido;
        this.recibida = LocalDateTime.now();
        this.estado = EstadoEntrada.PENDIENTE;
        this.intentos = 0;
    }

    public Long getId() {
        return id;
    }

    public CanalEntrada getCanal() {
        return canal;
    }

    public String getIdMensaje() {
        return idMensaje;
    }

    public String getSolicitanteNombre() {
        return solicitanteNombre;
    }

    public String getSolicitanteCorreo() {
        return solicitanteCorreo;
    }

    public String getAsunto() {
        return asunto;
    }

    public String getTexto() {
        return texto;
    }

    public String getInstruccion() {
        return instruccion;
    }

    public String getTipoPedido() {
        return tipoPedido;
    }

    public LocalDateTime getRecibida() {
        return recibida;
    }

    public EstadoEntrada getEstado() {
        return estado;
    }

    public String getError() {
        return error;
    }

    public int getIntentos() {
        return intentos;
    }

    public String getAvisos() {
        return avisos;
    }

    /** Empieza un intento de lectura. */
    public void empezarLectura() {
        this.estado = EstadoEntrada.LEYENDO;
        this.intentos++;
    }

    /** Leída: sus propuestas ya están guardadas. */
    public void leida(String avisosJson) {
        this.estado = EstadoEntrada.LEIDA;
        this.error = null;
        this.avisos = avisosJson;
    }

    /** El intento ha fallado pero quedan más: vuelve a la cola, con el motivo a la vista. */
    public void pendienteTrasFallo(String motivo) {
        this.estado = EstadoEntrada.PENDIENTE;
        this.error = motivo;
    }

    /** No se ha podido leer: se queda en la pantalla con su motivo y un botón de reintentar. */
    public void fallida(String motivo) {
        this.estado = EstadoEntrada.ERROR;
        this.error = motivo;
    }

    /** Vuelve a empezar desde cero (el «Reintentar» de una fallida, o un cambio de tipo). */
    public void reiniciar() {
        this.estado = EstadoEntrada.PENDIENTE;
        this.error = null;
        this.intentos = 0;
    }

    public void fijarTipo(String tipo) {
        this.tipoPedido = tipo;
    }

    public Long getSolicitanteId() {
        return solicitanteId;
    }

    public boolean isDirecta() {
        return directa;
    }

    /** De quién es y si la quiere directa: se dice al recibirla, antes de guardarla. */
    public void deParteDe(Long solicitanteId, boolean directa) {
        this.solicitanteId = solicitanteId;
        this.directa = directa;
    }

    /** El envío directo no ha podido ser: desde ahora es una entrada como las demás. */
    public void yaNoEsDirecta() {
        this.directa = false;
    }

    /** Leída sin pasar por la IA (la mandó Claude ya leída, o se envió directa). */
    public void leidaSinIa(String avisosJson) {
        this.estado = EstadoEntrada.LEIDA;
        this.error = null;
        this.avisos = avisosJson;
    }

    public LocalDateTime getRespondida() {
        return respondida;
    }

    /** Se ha contestado a quien la reenvió: una entrada se contesta una sola vez, aunque se vuelva a leer. */
    public void marcarRespondida() {
        this.respondida = LocalDateTime.now();
    }
}
