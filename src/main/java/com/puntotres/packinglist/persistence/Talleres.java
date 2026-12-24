package com.puntotres.packinglist.persistence;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Los talleres de /talleres y en cuál se hace cada modelo.
 *
 * El taller de un modelo es el de la última hoja de info de embalaje que se
 * generó para él. Los nombres se comparan recortados y sin mayúsculas
 * ({@link ArchivoHojasEmbalaje#claveTaller}).
 */
@Service
@Transactional
public class Talleres {

    static final int LARGO_NOMBRE = 60;

    /** Un taller de la lista, con cuántos modelos tiene enlazados. */
    public record TallerConModelos(Long id, String nombre, boolean activo, long modelos) {
    }

    private final TallerRepository talleres;
    private final ModeloRepository modelos;

    public Talleres(TallerRepository talleres, ModeloRepository modelos) {
        this.talleres = talleres;
        this.modelos = modelos;
    }

    /** Los activos primero y los inactivos al final, cada grupo por nombre, como en /clientes. */
    @Transactional(readOnly = true)
    public List<TallerConModelos> todos() {
        return talleres.findAll().stream()
                .sorted(Comparator.comparing((Taller taller) -> !taller.isActivo())
                        .thenComparing(Taller::getNombre, String.CASE_INSENSITIVE_ORDER))
                .map(taller -> new TallerConModelos(taller.getId(), taller.getNombre(), taller.isActivo(),
                        modelos.countByTallerId(taller.getId())))
                .toList();
    }

    /** Los nombres de los activos, para los desplegables. */
    @Transactional(readOnly = true)
    public List<String> nombresActivos() {
        return talleres.findAll().stream().filter(Taller::isActivo).map(Taller::getNombre)
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** @throws IllegalArgumentException con el motivo, para enseñarlo tal cual */
    public Taller alta(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            throw new IllegalArgumentException("Falta el nombre del taller.");
        }
        if (limpio.length() > LARGO_NOMBRE) {
            throw new IllegalArgumentException("El nombre es demasiado largo: como mucho " + LARGO_NOMBRE + " letras.");
        }
        porNombre(limpio).ifPresent(otro -> {
            throw new IllegalArgumentException("Ya hay un taller que se llama " + otro.getNombre()
                    + (otro.isActivo() ? "." : ", pero está inactivo: reactívalo en la lista."));
        });
        return talleres.save(new Taller(limpio));
    }

    public Taller cambiarActivo(Long id, boolean activo) {
        Taller taller = existente(id);
        taller.cambiarActivo(activo);
        return taller;
    }

    /** Borra un taller sin modelos; con ellos se perdería dónde se hacen, así que solo se puede inactivar. */
    public Taller borrar(Long id) {
        Taller taller = existente(id);
        long suyos = modelos.countByTallerId(id);
        if (suyos > 0) {
            throw new IllegalArgumentException(taller.getNombre() + " no se puede borrar porque tiene " + suyos
                    + (suyos == 1 ? " modelo enlazado" : " modelos enlazados") + ": hazlo inactivo.");
        }
        talleres.delete(taller);
        return taller;
    }

    /** El nombre del taller donde se hizo el modelo la última vez, o vacío si no se sabe. */
    @Transactional(readOnly = true)
    public String nombreDelModelo(String cliente, String codigoModelo) {
        return modelo(cliente, codigoModelo).map(Modelo::getTallerId).flatMap(talleres::findById)
                .map(Taller::getNombre).orElse("");
    }

    /**
     * Apunta que el modelo se hace en ese taller. Devuelve false, sin tocar
     * nada, si el modelo no está en el catálogo o el taller no está en la
     * lista (el de una hoja antigua importada).
     */
    public boolean enlazar(String cliente, String codigoModelo, String nombreTaller) {
        Optional<Taller> taller = porNombre(nombreTaller);
        Optional<Modelo> modelo = modelo(cliente, codigoModelo);
        if (taller.isEmpty() || modelo.isEmpty()) {
            return false;
        }
        modelo.get().setTallerId(taller.get().getId());
        return true;
    }

    private Optional<Modelo> modelo(String cliente, String codigo) {
        if (cliente == null || codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }
        return modelos.findByClienteAndCodigo(cliente.trim().toUpperCase(java.util.Locale.ROOT),
                codigo.trim().toUpperCase(java.util.Locale.ROOT));
    }

    private Optional<Taller> porNombre(String nombre) {
        String clave = ArchivoHojasEmbalaje.claveTaller(nombre);
        return talleres.findAll().stream()
                .filter(taller -> ArchivoHojasEmbalaje.claveTaller(taller.getNombre()).equals(clave)).findFirst();
    }

    private Taller existente(Long id) {
        return talleres.findById(id).orElseThrow(() -> new IllegalArgumentException("Ese taller ya no existe."));
    }
}
