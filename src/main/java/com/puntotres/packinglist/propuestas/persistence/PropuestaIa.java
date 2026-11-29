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
 * Una cosa que la IA propone dar de alta (una piel, un prototipo): no un
 * correo ni un fichero, así que una entrada puede dar varias. No escribe nada
 * en el sistema hasta que una persona la acepta. {@code tipo} nulo = sin
 * clasificar.
 *
 * Se llama {@code PropuestaIa} y no {@code Propuesta} porque
 * {@code BibliotecaPieles.Propuesta} ya existe y es otra cosa (la propuesta de
 * enlazar una piel de cliente con su ficha).
 */
@Entity
@Table(name = "propuesta")
public class PropuestaIa {

    /** Lo que cabe en {@code titulo}. */
    public static final int LARGO_TITULO = 300;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "entrada_id", nullable = false)
    private Long entradaId;

    @Column(name = "tipo", length = 40)
    private String tipo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoPropuesta estado;

    @Column(name = "titulo", length = LARGO_TITULO, nullable = false)
    private String titulo;

    /** JSON: lo extraído y, encima, lo que la persona corrija. */
    @Column(name = "datos", nullable = false)
    private String datos;

    /** JSON: los avisos del casado, cada uno con su campo. */
    @Column(name = "avisos", nullable = false)
    private String avisos;

    /** A dónde fue al aceptarla ({@code ficha_piel:12}), para enlazar. */
    @Column(name = "resultado", length = 200)
    private String resultado;

    @Column(name = "creada", nullable = false)
    private LocalDateTime creada;

    @Column(name = "resuelta_en")
    private LocalDateTime resueltaEn;

    /** Nulo mientras la pantalla no tenga login. */
    @Column(name = "resuelta_por")
    private Long resueltaPor;

    @Column(name = "motivo_descarte")
    private String motivoDescarte;

    protected PropuestaIa() {
        // Constructor para JPA.
    }

    public PropuestaIa(Long entradaId, String tipo, String titulo, String datos, String avisos) {
        this.entradaId = entradaId;
        this.tipo = tipo;
        this.titulo = recortar(titulo);
        this.datos = datos;
        this.avisos = avisos;
        this.estado = EstadoPropuesta.PENDIENTE;
        this.creada = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getEntradaId() {
        return entradaId;
    }

    public String getTipo() {
        return tipo;
    }

    public EstadoPropuesta getEstado() {
        return estado;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDatos() {
        return datos;
    }

    public String getAvisos() {
        return avisos;
    }

    public String getResultado() {
        return resultado;
    }

    public LocalDateTime getCreada() {
        return creada;
    }

    public LocalDateTime getResueltaEn() {
        return resueltaEn;
    }

    public Long getResueltaPor() {
        return resueltaPor;
    }

    public String getMotivoDescarte() {
        return motivoDescarte;
    }

    public boolean pendiente() {
        return estado == EstadoPropuesta.PENDIENTE;
    }

    /** Lo que la persona ha corregido en el formulario. */
    public void corregir(String datos) {
        this.datos = datos;
    }

    /** Pasa a otro tipo con sus datos de partida (cambiar el tipo a mano, sin IA). */
    public void cambiarTipo(String tipo, String titulo, String datos, String avisos) {
        this.tipo = tipo;
        this.titulo = recortar(titulo);
        this.datos = datos;
        this.avisos = avisos;
    }

    /** @param por el usuario de la app de modelos que acepta; null desde la pantalla del menú, que no tiene login */
    public void aceptar(String resultado, String datos, Long por) {
        this.estado = EstadoPropuesta.ACEPTADA;
        this.resultado = resultado;
        this.datos = datos;
        this.resueltaEn = LocalDateTime.now();
        this.resueltaPor = por;
    }

    /** @param por quien descarta, si se sabe */
    public void descartar(String motivo, Long por) {
        this.estado = EstadoPropuesta.DESCARTADA;
        this.motivoDescarte = motivo;
        this.resueltaEn = LocalDateTime.now();
        this.resueltaPor = por;
    }

    private static String recortar(String titulo) {
        String texto = titulo == null || titulo.isBlank() ? "Propuesta" : titulo.strip();
        return texto.length() <= LARGO_TITULO ? texto : texto.substring(0, LARGO_TITULO);
    }
}
