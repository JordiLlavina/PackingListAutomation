package com.puntotres.packinglist.model;

/**
 * Una caja tal como sale de las imágenes de detalle de una destinación.
 *
 * Los pesos son Double (no double) porque pueden faltar en la imagen:
 * null significa "desconocido" y es el {@code WeightInferenceService}
 * quien intenta calcularlos. numeroPalet tampoco viene de la imagen:
 * lo rellena el {@code PaletAssignmentService} (null = sin palet asignado).
 */
public class CajaData {

    /**
     * Prefijo de referencia de los cinturones: llevan talla (75-100) y su
     * propia plantilla de matriz de tallas. "ULL" (bolso) y "USL" (cartera)
     * son de talla única.
     */
    public static final String PREFIJO_CINTURON = "UBL";

    /**
     * Número de palet de una caja que se manda <b>sin palet</b>: un envío de
     * muy pocas cajas viaja suelto, así que no hay distribución de palets que
     * cruzar y tampoco es un dato que falte.
     *
     * Es un número y no null a propósito: null significa "esta caja debería
     * ir en un palet y no se sabe en cuál", que es lo que la revisión pinta en
     * rojo y hay que corregir a mano. El cero se ve en la columna PALET, se
     * conserva al recalcular y no vuelve a saltar la alerta. Lo que ningún
     * documento del cliente puede hacer es contarlo como un palet: ni suma su
     * tara, ni su volumen, ni se le imprime etiqueta.
     */
    public static final int SIN_PALET = 0;

    /** true si la caja va suelta: sin palet asignado (null) o con {@link #SIN_PALET}. */
    public static boolean vaSuelta(Integer numeroPalet) {
        return numeroPalet == null || numeroPalet == SIN_PALET;
    }

    /**
     * Número de caja de un artículo que la hoja no asocia a ninguna caja (un
     * bloque sin "Nº" que la lectura no ha sabido colocar). No es una caja: es
     * "falta el número", y se usa en vez de descartar el artículo para que
     * llegue a la revisión con sus unidades y se teclee allí. Los números del
     * operario empiezan en 1, así que el 0 no pisa ninguno.
     */
    public static final int SIN_NUMERO_CAJA = 0;

    private int numeroCaja;
    private String numeroPedido;
    private String referencia;
    private String codigoColor;
    private String tamanoCaja;
    private int cantidad;
    private Double pesoNetoKg;
    private Double pesoBrutoKg;
    /** De dónde salen los dos pesos de arriba; null = medidos, o sin peso (ver {@link OrigenPeso}). */
    private OrigenPeso origenPeso;
    private Integer numeroPalet;
    // Opcionales según cliente (null si el JSON no los trae): talla del
    // artículo (cinturones AMI, SIZE de APC), nombre comercial del modelo,
    // código de livraison de APC y canal de la línea (DESTINATION de APC).
    private String talla;
    private String modelo;
    private String livraisonCode;
    private String canal;

    // Constructor por defecto (para creación con setters)
    public CajaData() {
    }

    // Constructor para pruebas y creación simplificada
    public CajaData(String referencia, String codigoColor, String talla, int cantidad, Double pesoNetoKg, Double pesoBrutoKg) {
        this.referencia = referencia;
        this.codigoColor = codigoColor;
        this.talla = talla;
        this.cantidad = cantidad;
        this.pesoNetoKg = pesoNetoKg;
        this.pesoBrutoKg = pesoBrutoKg;
    }

    public int getNumeroCaja() { return numeroCaja; }
    public void setNumeroCaja(int numeroCaja) { this.numeroCaja = numeroCaja; }

    public String getNumeroPedido() { return numeroPedido; }
    public void setNumeroPedido(String numeroPedido) { this.numeroPedido = numeroPedido; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public String getCodigoColor() { return codigoColor; }
    public void setCodigoColor(String codigoColor) { this.codigoColor = codigoColor; }

    public String getTamanoCaja() { return tamanoCaja; }
    public void setTamanoCaja(String tamanoCaja) { this.tamanoCaja = tamanoCaja; }

    public int getCantidad() { return cantidad; }
    public void setCantidad(int cantidad) { this.cantidad = cantidad; }

    public Double getPesoNetoKg() { return pesoNetoKg; }
    public void setPesoNetoKg(Double pesoNetoKg) { this.pesoNetoKg = pesoNetoKg; }

    public Double getPesoBrutoKg() { return pesoBrutoKg; }
    public void setPesoBrutoKg(Double pesoBrutoKg) { this.pesoBrutoKg = pesoBrutoKg; }

    public OrigenPeso getOrigenPeso() { return origenPeso; }
    public void setOrigenPeso(OrigenPeso origenPeso) { this.origenPeso = origenPeso; }

    /**
     * Lleva algún peso y alguien lo ha pesado: tecleado en la revisión o
     * llegado con el envío. Lo que la inferencia ha calculado no cuenta, sea
     * con pesos del envío o del catálogo.
     */
    public boolean tienePesoMedido() {
        return (pesoNetoKg != null || pesoBrutoKg != null)
                && (origenPeso == null || origenPeso == OrigenPeso.MEDIDO);
    }

    public Integer getNumeroPalet() { return numeroPalet; }
    public void setNumeroPalet(Integer numeroPalet) { this.numeroPalet = numeroPalet; }

    public String getTalla() { return talla; }
    public void setTalla(String talla) { this.talla = talla; }

    public String getModelo() { return modelo; }
    public void setModelo(String modelo) { this.modelo = modelo; }

    public String getLivraisonCode() { return livraisonCode; }
    public void setLivraisonCode(String livraisonCode) { this.livraisonCode = livraisonCode; }

    public String getCanal() { return canal; }
    public void setCanal(String canal) { this.canal = canal; }

    public boolean esCinturon() {
        return esCinturon(referencia);
    }

    /**
     * Lo mismo cuando solo se tiene la referencia suelta, sin caja montada.
     *
     * Vive aquí y no duplicado en cada servicio porque "qué es un cinturón" es
     * una sola decisión: el generador de AMI elige con ella la plantilla de
     * matriz de tallas, y el agrupador de cajas de la entrada por taller
     * decide con ella que un cinturón no puede compartir bulto con un bolso.
     */
    public static boolean esCinturon(String referencia) {
        return referencia != null && referencia.startsWith(PREFIJO_CINTURON);
    }

    public boolean tienePesosCompletos() {
        return pesoNetoKg != null && pesoBrutoKg != null;
    }
}
