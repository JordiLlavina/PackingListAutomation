package com.puntotres.packinglist.propuestas.ia;

/**
 * Una lectura con IA que no ha salido, con un mensaje pensado para enseñarse.
 *
 * {@link #reintentable()} dice si tiene sentido volver a intentarlo solo: un
 * corte de red o una API saturada, sí; una petición que la API rechaza, un
 * documento que el modelo se niega a leer o una respuesta cortada por
 * longitud, no —saldría lo mismo y se pagaría otra vez—.
 * {@link #modeloInexistente()} separa además el caso del modelo elegido que ya
 * no existe: sustituirlo por otro en silencio cambiaría el coste y la calidad
 * sin que nadie lo supiera.
 */
public class LecturaFallida extends RuntimeException {

    private final boolean modeloInexistente;
    private final boolean reintentable;

    /** Un fallo pasajero: se reintentará. */
    public LecturaFallida(String mensaje) {
        this(mensaje, null, false, true);
    }

    /** Un fallo pasajero: se reintentará. */
    public LecturaFallida(String mensaje, Throwable causa) {
        this(mensaje, causa, false, true);
    }

    /** Con {@code modeloInexistente}, un fallo que no se reintenta. */
    public LecturaFallida(String mensaje, Throwable causa, boolean modeloInexistente) {
        this(mensaje, causa, modeloInexistente, !modeloInexistente);
    }

    private LecturaFallida(String mensaje, Throwable causa, boolean modeloInexistente, boolean reintentable) {
        super(mensaje, causa);
        this.modeloInexistente = modeloInexistente;
        this.reintentable = reintentable;
    }

    /** Un fallo que saldría igual al repetirlo: no se reintenta. */
    public static LecturaFallida definitiva(String mensaje, Throwable causa) {
        return new LecturaFallida(mensaje, causa, false, false);
    }

    public boolean modeloInexistente() {
        return modeloInexistente;
    }

    public boolean reintentable() {
        return reintentable;
    }
}
