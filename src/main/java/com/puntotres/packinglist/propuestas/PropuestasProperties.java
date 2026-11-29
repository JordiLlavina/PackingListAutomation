package com.puntotres.packinglist.propuestas;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.puntotres.packinglist.propuestas.persistence.PasoIa;

/**
 * Lo configurable del centro de propuestas de la IA ({@code propuestas} en el
 * yml): qué modelos se pueden elegir y cuánto cuestan, el email de referencia
 * con el que se estima un coste antes de haber medido ninguno, y el buzón del
 * canal de correo.
 *
 * Los precios son un dato que cambia, como las taras: por eso viven aquí y no
 * en el código, y ningún test fija uno del yml.
 */
@ConfigurationProperties(prefix = "propuestas")
public class PropuestasProperties {

    /** El modelo de una lectura que no tiene ajuste guardado. */
    private String modeloPorDefecto = "";

    /** Los modelos que se pueden elegir en los ajustes. Uno que no esté aquí se rechaza, venga de donde venga. */
    private List<ModeloIa> modelos = new ArrayList<>();

    /** Los tokens de un email de referencia por paso: con qué se estima un coste que aún no se ha medido. */
    private Map<PasoIa, Referencia> referencia = new EnumMap<>(PasoIa.class);

    private Ia ia = new Ia();
    private Correo correo = new Correo();
    private ModelosNuevos modelosNuevos = new ModelosNuevos();
    private Mcp mcp = new Mcp();

    /** Un modelo elegible, con sus precios en dólares por millón de tokens. */
    public static class ModeloIa {

        private String id = "";
        private String nombre = "";
        private double entrada;
        private double salida;
        private Double cacheLectura;
        private Double cacheEscritura;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id == null ? "" : id.trim();
        }

        /** Como se enseña en la pantalla; el id si no se le ha puesto nombre. */
        public String getNombre() {
            return nombre.isBlank() ? id : nombre;
        }

        public void setNombre(String nombre) {
            this.nombre = nombre == null ? "" : nombre.trim();
        }

        public double getEntrada() {
            return entrada;
        }

        public void setEntrada(double entrada) {
            this.entrada = entrada;
        }

        public double getSalida() {
            return salida;
        }

        public void setSalida(double salida) {
            this.salida = salida;
        }

        /** Lo leído de caché; si no se dice, la décima parte de la entrada. */
        public double getCacheLectura() {
            return cacheLectura != null ? cacheLectura : entrada * 0.1;
        }

        public void setCacheLectura(Double cacheLectura) {
            this.cacheLectura = cacheLectura;
        }

        /** Lo escrito en caché; si no se dice, la entrada con su recargo del 25 %. */
        public double getCacheEscritura() {
            return cacheEscritura != null ? cacheEscritura : entrada * 1.25;
        }

        public void setCacheEscritura(Double cacheEscritura) {
            this.cacheEscritura = cacheEscritura;
        }
    }

    /** Tokens de entrada y de salida de un email de referencia en un paso. */
    public static class Referencia {

        private long entrada;
        private long salida;

        public long getEntrada() {
            return entrada;
        }

        public void setEntrada(long entrada) {
            this.entrada = entrada;
        }

        public long getSalida() {
            return salida;
        }

        public void setSalida(long salida) {
            this.salida = salida;
        }
    }

    /** La lectura con IA. Con {@code activa: false} (el perfil de los tests) nunca se llama a la API. */
    public static class Ia {

        private boolean activa = true;
        private String esfuerzo = "high";

        public boolean isActiva() {
            return activa;
        }

        public void setActiva(boolean activa) {
            this.activa = activa;
        }

        /** El esfuerzo de las lecturas, siempre explícito: el valor por defecto no es el mismo en todos los modelos. */
        public String getEsfuerzo() {
            return esfuerzo;
        }

        public void setEsfuerzo(String esfuerzo) {
            this.esfuerzo = esfuerzo == null || esfuerzo.isBlank() ? "high" : esfuerzo.trim().toLowerCase();
        }
    }

    /** El buzón del canal de correo (Microsoft Graph). Sin sus cuatro valores, el canal arranca apagado. */
    public static class Correo {

        private boolean activo = true;
        private String tenantId = "";
        private String clientId = "";
        private String clientSecret = "";
        private String direccion = "";

        public boolean isActivo() {
            return activo;
        }

        public void setActivo(boolean activo) {
            this.activo = activo;
        }

        public String getTenantId() {
            return tenantId;
        }

        public void setTenantId(String tenantId) {
            this.tenantId = limpio(tenantId);
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = limpio(clientId);
        }

        public String getClientSecret() {
            return clientSecret;
        }

        public void setClientSecret(String clientSecret) {
            this.clientSecret = limpio(clientSecret);
        }

        public String getDireccion() {
            return direccion;
        }

        public void setDireccion(String direccion) {
            this.direccion = limpio(direccion);
        }

        /** Con el interruptor puesto y los cuatro valores: lo que hace falta para hablar con el buzón. */
        public boolean configurado() {
            return activo && !tenantId.isEmpty() && !clientId.isEmpty() && !clientSecret.isEmpty()
                    && !direccion.isEmpty();
        }

        private static String limpio(String valor) {
            return valor == null ? "" : valor.trim();
        }
    }

    /** El punto /mcp por el que las sesiones de Claude buscan y proponen. Apagado, contesta 404. */
    public static class Mcp {

        private boolean activo = true;

        public boolean isActivo() {
            return activo;
        }

        public void setActivo(boolean activo) {
            this.activo = activo;
        }
    }

    /** La consulta diaria a la API de qué modelos existen. */
    public static class ModelosNuevos {

        private boolean activo = true;

        public boolean isActivo() {
            return activo;
        }

        public void setActivo(boolean activo) {
            this.activo = activo;
        }
    }

    public String getModeloPorDefecto() {
        return modeloPorDefecto;
    }

    public void setModeloPorDefecto(String modeloPorDefecto) {
        this.modeloPorDefecto = modeloPorDefecto == null ? "" : modeloPorDefecto.trim();
    }

    public List<ModeloIa> getModelos() {
        return modelos;
    }

    public void setModelos(List<ModeloIa> modelos) {
        this.modelos = modelos == null ? new ArrayList<>() : modelos;
    }

    public Map<PasoIa, Referencia> getReferencia() {
        return referencia;
    }

    public void setReferencia(Map<PasoIa, Referencia> referencia) {
        this.referencia = referencia == null ? new EnumMap<>(PasoIa.class) : referencia;
    }

    public Ia getIa() {
        return ia;
    }

    public void setIa(Ia ia) {
        this.ia = ia;
    }

    public Correo getCorreo() {
        return correo;
    }

    public void setCorreo(Correo correo) {
        this.correo = correo;
    }

    public Mcp getMcp() {
        return mcp;
    }

    public void setMcp(Mcp mcp) {
        this.mcp = mcp;
    }

    public ModelosNuevos getModelosNuevos() {
        return modelosNuevos;
    }

    public void setModelosNuevos(ModelosNuevos modelosNuevos) {
        this.modelosNuevos = modelosNuevos;
    }

    /** El modelo de la lista con ese id. */
    public Optional<ModeloIa> modelo(String id) {
        return modelos.stream().filter(modelo -> modelo.getId().equals(id)).findFirst();
    }
}
