package com.puntotres.packinglist.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Todo lo que lleva impresa una hoja de «Info de embalaje» para el taller.
 *
 * Es el snapshot que se guarda (serializado a JSON) en {@code hoja_embalaje.datos}:
 * lo guardado tiene que ser lo que se mandó, no lo que diga hoy el pedido o la
 * memoria del artículo. La foto del modelo no forma parte: se vuelve a buscar
 * en el catálogo por {@code codigoModelo} al regenerar.
 *
 * Va en {@code model} y no en {@code service.embalaje} para que la capa de
 * persistencia no dependa de los servicios. Los textos nulos se normalizan a
 * vacío para que ni el documento ni el JSON guardado tengan que distinguir
 * «no hay» de «está en blanco».
 *
 * {@code instruccionEspecial} solo la traen hojas antiguas: el campo se quitó
 * del formulario, pero regenerarlas tiene que seguir imprimiéndola.
 */
public record DatosHojaEmbalaje(
        String cliente,
        String nombreCliente,
        String temporada,
        String taller,
        int numeroEnvio,
        String nota,
        LocalDate fecha,
        String referencia,
        String codigoColor,
        String descripcionColor,
        String nombreBolso,
        String codigoModelo,
        String medidaCaja,
        Integer unidadesPorCaja,
        String bolsaTela,
        String etiquetaInterior,
        String instruccionEspecial,
        List<DestinacionHoja> destinaciones,
        String repartoCajas,
        String comentarios,
        String enlaceVideo,
        String nombrePiel) {

    /** Una hoja sin nombre de piel, como las guardadas antes de que se imprimiera. */
    public DatosHojaEmbalaje(String cliente, String nombreCliente, String temporada, String taller, int numeroEnvio,
                             String nota, LocalDate fecha, String referencia, String codigoColor,
                             String descripcionColor, String nombreBolso, String codigoModelo, String medidaCaja,
                             Integer unidadesPorCaja, String bolsaTela, String etiquetaInterior,
                             String instruccionEspecial, List<DestinacionHoja> destinaciones, String repartoCajas,
                             String comentarios, String enlaceVideo) {
        this(cliente, nombreCliente, temporada, taller, numeroEnvio, nota, fecha, referencia, codigoColor,
                descripcionColor, nombreBolso, codigoModelo, medidaCaja, unidadesPorCaja, bolsaTela, etiquetaInterior,
                instruccionEspecial, destinaciones, repartoCajas, comentarios, enlaceVideo, "");
    }

    /** Una fila de la tabla de destinaciones: a dónde va, con qué pedido y cuántas unidades. */
    public record DestinacionHoja(String destino, String pedido, int cantidad) {
        public DestinacionHoja {
            destino = vacioSiNulo(destino);
            pedido = vacioSiNulo(pedido);
        }
    }

    public DatosHojaEmbalaje {
        cliente = vacioSiNulo(cliente);
        nombreCliente = vacioSiNulo(nombreCliente);
        temporada = vacioSiNulo(temporada);
        taller = vacioSiNulo(taller);
        nota = vacioSiNulo(nota);
        referencia = vacioSiNulo(referencia);
        codigoColor = vacioSiNulo(codigoColor);
        descripcionColor = vacioSiNulo(descripcionColor);
        nombreBolso = vacioSiNulo(nombreBolso);
        codigoModelo = vacioSiNulo(codigoModelo);
        medidaCaja = vacioSiNulo(medidaCaja);
        bolsaTela = vacioSiNulo(bolsaTela);
        etiquetaInterior = vacioSiNulo(etiquetaInterior);
        instruccionEspecial = vacioSiNulo(instruccionEspecial);
        repartoCajas = vacioSiNulo(repartoCajas);
        comentarios = vacioSiNulo(comentarios);
        enlaceVideo = vacioSiNulo(enlaceVideo);
        nombrePiel = vacioSiNulo(nombrePiel);
        destinaciones = destinaciones == null ? List.of() : List.copyOf(destinaciones);
    }

    private static String vacioSiNulo(String texto) {
        return texto == null ? "" : texto;
    }

    /** La misma hoja con otro taller. */
    public DatosHojaEmbalaje conTaller(String otro) {
        return new DatosHojaEmbalaje(cliente, nombreCliente, temporada, otro, numeroEnvio, nota, fecha, referencia,
                codigoColor, descripcionColor, nombreBolso, codigoModelo, medidaCaja, unidadesPorCaja, bolsaTela,
                etiquetaInterior, instruccionEspecial, destinaciones, repartoCajas, comentarios, enlaceVideo,
                nombrePiel);
    }

    /** La misma hoja con otras destinaciones y su reparto. */
    public DatosHojaEmbalaje conDestinaciones(List<DestinacionHoja> otras, String reparto) {
        return new DatosHojaEmbalaje(cliente, nombreCliente, temporada, taller, numeroEnvio, nota, fecha, referencia,
                codigoColor, descripcionColor, nombreBolso, codigoModelo, medidaCaja, unidadesPorCaja, bolsaTela,
                etiquetaInterior, instruccionEspecial, otras, reparto, comentarios, enlaceVideo, nombrePiel);
    }

    /** El destino de la hoja si es el mismo en todas sus filas; vacío si hay varios o ninguno. */
    public String destinoUnico() {
        List<String> destinos = destinaciones.stream().map(d -> d.destino().strip()).toList();
        return !destinos.isEmpty() && destinos.stream().allMatch(destinos.get(0)::equalsIgnoreCase)
                ? destinos.get(0) : "";
    }

    /** Total de unidades del artículo: la suma de sus destinaciones. */
    public int totalUnidades() {
        return destinaciones.stream().mapToInt(DestinacionHoja::cantidad).sum();
    }

    /** Si hay enlace al vídeo (y por tanto sale el QR). */
    public boolean tieneEnlace() {
        return !enlaceVideo.isBlank();
    }
}
