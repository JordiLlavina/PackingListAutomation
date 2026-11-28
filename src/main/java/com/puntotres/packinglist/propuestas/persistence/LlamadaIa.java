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
 * Una llamada al modelo: con qué modelo, cuántos tokens y cuánto tardó. Los
 * tokens van aquí y no en la propuesta porque una sola llamada puede dar seis
 * propuestas y el coste es de la llamada. Se guardan tokens y no dólares: el
 * importe se calcula al enseñarlo, con los precios del momento.
 *
 * Las de una prueba de modelos ({@code prueba}) no salen de una lectura real:
 * no cuentan en el coste medido y guardan lo que devolvió el modelo (o su
 * error) para volver a ver la comparación.
 */
@Entity
@Table(name = "llamada_ia")
public class LlamadaIa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "entrada_id", nullable = false)
    private Long entradaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "paso", length = 20, nullable = false)
    private PasoIa paso;

    /** La clave del tipo; nula al clasificar. */
    @Column(name = "tipo", length = 40)
    private String tipo;

    @Column(name = "modelo", length = 80, nullable = false)
    private String modelo;

    @Column(name = "tokens_entrada", nullable = false)
    private long tokensEntrada;

    @Column(name = "tokens_salida", nullable = false)
    private long tokensSalida;

    @Column(name = "tokens_cache_leidos", nullable = false)
    private long tokensCacheLeidos;

    @Column(name = "tokens_cache_escritos", nullable = false)
    private long tokensCacheEscritos;

    @Column(name = "segundos", nullable = false)
    private double segundos;

    @Column(name = "cuando", nullable = false)
    private LocalDateTime cuando;

    @Column(name = "prueba", nullable = false)
    private boolean prueba;

    @Column(name = "prueba_id", length = 40)
    private String pruebaId;

    @Column(name = "resultado")
    private String resultado;

    @Column(name = "error")
    private String error;

    protected LlamadaIa() {
        // Constructor para JPA.
    }

    /** Una llamada de una lectura real. */
    public LlamadaIa(Long entradaId, PasoIa paso, String tipo, String modelo, long tokensEntrada, long tokensSalida,
                     long tokensCacheLeidos, long tokensCacheEscritos, double segundos) {
        this.entradaId = entradaId;
        this.paso = paso;
        this.tipo = tipo;
        this.modelo = modelo;
        this.tokensEntrada = tokensEntrada;
        this.tokensSalida = tokensSalida;
        this.tokensCacheLeidos = tokensCacheLeidos;
        this.tokensCacheEscritos = tokensCacheEscritos;
        this.segundos = segundos;
        this.cuando = LocalDateTime.now();
        this.prueba = false;
    }

    /** La marca como de una prueba de modelos, con lo que devolvió el modelo o el error que dio. */
    public LlamadaIa dePrueba(String pruebaId, String resultado, String error) {
        this.prueba = true;
        this.pruebaId = pruebaId;
        this.resultado = resultado;
        this.error = error;
        return this;
    }

    public Long getId() {
        return id;
    }

    public Long getEntradaId() {
        return entradaId;
    }

    public PasoIa getPaso() {
        return paso;
    }

    public String getTipo() {
        return tipo;
    }

    public String getModelo() {
        return modelo;
    }

    public long getTokensEntrada() {
        return tokensEntrada;
    }

    public long getTokensSalida() {
        return tokensSalida;
    }

    public long getTokensCacheLeidos() {
        return tokensCacheLeidos;
    }

    public long getTokensCacheEscritos() {
        return tokensCacheEscritos;
    }

    public double getSegundos() {
        return segundos;
    }

    public LocalDateTime getCuando() {
        return cuando;
    }

    public boolean isPrueba() {
        return prueba;
    }

    public String getPruebaId() {
        return pruebaId;
    }

    public String getResultado() {
        return resultado;
    }

    public String getError() {
        return error;
    }
}
