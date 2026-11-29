package com.puntotres.packinglist.propuestas.modelos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;
import com.puntotres.packinglist.propuestas.ia.CosteIa;
import com.puntotres.packinglist.propuestas.ia.Extraccion;
import com.puntotres.packinglist.propuestas.ia.LectorIaClaude;
import com.puntotres.packinglist.propuestas.ia.Material;
import com.puntotres.packinglist.propuestas.tipo.TipoPropuesta;

/**
 * No es un test: es la herramienta que comprueba, <b>gastando API</b>, que la
 * API de verdad acepta el esquema y las instrucciones de los tres tipos de la
 * app de modelos (prototipo, modelo nuevo, orden a Bachir), con cada modelo de
 * la lista del yml. Se lanza a mano:
 *
 * <pre>mvn test "-Dskip.frontend=true" "-Dtest=TiposDeLaAppRealTool"</pre>
 *
 * (con {@code -Dpropuestas.modelo=…} solo ese modelo). Los tres mensajes que
 * manda son <b>inventados</b>, escritos sin haber visto ningún correo real de
 * un prototipo ni de una orden: sirven para saber que la petición vale, no
 * que las instrucciones lean bien el material de verdad. Deja lo devuelto en
 * {@code target/propuestas/tipos-de-la-app/} e imprime segundos, tokens e
 * importe con los precios del yml.
 */
@SpringBootTest
class TiposDeLaAppRealTool {

    /** Mensajes de mentira, uno por tipo. Ningún cliente los ha escrito. */
    private static final Map<String, String> INVENTADOS = Map.of(
            TipoPrototipo.CLAVE, """
                    Bonjour, veuillez trouver ci-joint la fiche technique du nouveau prototype pour AMI, saison SS27.
                    Nom provisoire: PROTO DEMO A. Sac porté épaule, cuir de veau lisse, coloris noir.
                    Dimensions 28 x 18 x 9 cm, doublure coton, fermoir aimanté laiton.""",
            TipoModeloNuevo.CLAVE, """
                    Ficha técnica. Cliente: APC. Referencia: PXDEMO-F61999. Nombre: Sac Demi-Lune Mini.
                    Temporada FALL 26. Bolso de piel de vacuno graneado, color nuez. Forro de algodón.""",
            TipoOrdenTaller.CLAVE, """
                    Hola Bachir, en el ULL027 de AMI hay que cambiar la cremallera por una dorada del número 5
                    y alargar el asa dos centímetros. Gracias.""");

    @Autowired
    private List<TipoPropuesta> tipos;

    @Autowired
    private PropuestasProperties props;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void laApiAceptaLosTresTiposConCadaModelo() throws IOException {
        LectorIaClaude lector = new LectorIaClaude(props.getIa().getEsfuerzo(), mapper, System::getenv);
        if (!lector.disponible()) {
            throw new IllegalStateException("Falta la variable de entorno ANTHROPIC_API_KEY");
        }
        String soloUno = System.getProperty("propuestas.modelo");
        List<String> modelos = soloUno != null ? List.of(soloUno)
                : props.getModelos().stream().map(ModeloIa::getId).toList();
        Path salida = Path.of("target", "propuestas", "tipos-de-la-app");
        Files.createDirectories(salida);
        double total = 0;
        System.out.printf("%n=== Mensajes INVENTADOS, %d tipos x %d modelos ===%n", INVENTADOS.size(), modelos.size());
        for (TipoPropuesta tipo : tipos) {
            String mensaje = INVENTADOS.get(tipo.clave());
            if (mensaje == null) {
                continue;
            }
            for (String modelo : modelos) {
                Extraccion extraccion = lector.extraer(modelo, new Material(mensaje, null, List.of()), tipo);
                ObjectNode informe = mapper.createObjectNode();
                informe.put("aviso", "Mensaje inventado: no es de ningún cliente.");
                informe.set("extraido", extraccion.json());
                Files.writeString(salida.resolve(tipo.clave() + " " + modelo + ".json"), informe.toPrettyString());
                Double importe = props.modelo(modelo).map(precios -> CosteIa.importe(precios, extraccion.uso()))
                        .orElse(null);
                total += importe == null ? 0 : importe;
                System.out.printf(Locale.ROOT, "%-14s %-20s %5.1f s  %6d entrada  %5d salida  %s  %s%n", tipo.clave(),
                        modelo, extraccion.uso().segundos(), extraccion.uso().entrada(), extraccion.uso().salida(),
                        importe == null ? "(sin precio)" : String.format(Locale.ROOT, "%.4f $", importe),
                        extraccion.json().path("elementos").toString().replaceAll("\\s+", " "));
            }
        }
        System.out.printf(Locale.ROOT, "=== total: %.4f $ · resultados en %s ===%n%n", total, salida.toAbsolutePath());
    }
}
