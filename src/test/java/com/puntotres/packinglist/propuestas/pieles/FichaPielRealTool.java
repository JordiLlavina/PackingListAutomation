package com.puntotres.packinglist.propuestas.pieles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.PropuestasProperties.ModeloIa;
import com.puntotres.packinglist.propuestas.ia.CosteIa;
import com.puntotres.packinglist.propuestas.ia.DocumentoParaIa;
import com.puntotres.packinglist.propuestas.ia.Extraccion;
import com.puntotres.packinglist.propuestas.ia.LectorIaClaude;
import com.puntotres.packinglist.propuestas.ia.Material;
import com.puntotres.packinglist.propuestas.tipo.Casado;
import com.puntotres.packinglist.propuestas.tipo.ContextoEntrada;

/**
 * Lee fichas técnicas de piel DE VERDAD con Claude y mide lo que cuesta: es
 * con lo que se afinan las instrucciones y se compara un modelo con otro.
 * <b>Gasta API</b>, por eso no es un test: no acaba en {@code Test} y la suite
 * no la corre.
 *
 * <pre>
 * mvn test "-Dskip.frontend=true" "-Dtest=FichaPielRealTool" "-Dpropuestas.fichas=C:\ruta\a\las\fichas"
 *          "-Dpropuestas.modelo=claude-sonnet-5-5" "-Dpropuestas.esfuerzo=high"
 * </pre>
 *
 * Lee cada PDF o imagen de la carpeta por separado, como si se hubiera soltado
 * en la pantalla con el tipo «Ficha de piel», y deja en
 * {@code target/propuestas/<modelo>/} un JSON por fichero con lo que devolvió
 * el modelo y lo que sale de casarlo (dos ejecuciones se comparan con un
 * diff). Imprime la medida: segundos, tokens e importe con los precios del
 * yml. Sin {@code -Dpropuestas.modelo} usa el de por defecto; para comparar,
 * se lanza una vez por modelo.
 *
 * Necesita {@code ANTHROPIC_API_KEY}. El casado corre contra una biblioteca
 * vacía (la base en memoria de los tests): todos los proveedores salen como
 * nuevos, que aquí no importa.
 */
@SpringBootTest
class FichaPielRealTool {

    @Autowired
    private TipoFichaPiel tipo;

    @Autowired
    private PropuestasProperties props;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void leerLasFichasDeLaCarpeta() throws IOException {
        Path carpeta = Path.of(System.getProperty("propuestas.fichas", "docs/Propuestas IA/fichas de prueba"));
        String modelo = System.getProperty("propuestas.modelo", props.getModeloPorDefecto());
        String esfuerzo = System.getProperty("propuestas.esfuerzo", props.getIa().getEsfuerzo());
        if (!Files.isDirectory(carpeta)) {
            throw new IllegalStateException("No existe la carpeta de fichas " + carpeta.toAbsolutePath()
                    + ": pásala con -Dpropuestas.fichas=...");
        }
        LectorIaClaude lector = new LectorIaClaude(esfuerzo, mapper, System::getenv);
        if (!lector.disponible()) {
            throw new IllegalStateException("Falta la variable de entorno ANTHROPIC_API_KEY");
        }
        ModeloIa precios = props.modelo(modelo).orElse(null);
        Path salida = Path.of("target", "propuestas", modelo);
        Files.createDirectories(salida);

        List<Path> fichas;
        try (Stream<Path> ficheros = Files.list(carpeta)) {
            fichas = ficheros.filter(Files::isRegularFile).filter(FichaPielRealTool::legible).sorted().toList();
        }
        System.out.printf("%n=== %d fichas de %s con %s (esfuerzo %s) ===%n", fichas.size(), carpeta, modelo, esfuerzo);
        double total = 0;
        for (Path ficha : fichas) {
            String nombre = ficha.getFileName().toString();
            Material material = new Material(null, null, List.of(new DocumentoParaIa(1, nombre, mime(nombre),
                    Files.readAllBytes(ficha))));
            Extraccion extraccion = lector.extraer(modelo, material, tipo);

            ObjectNode informe = mapper.createObjectNode();
            informe.set("extraido", extraccion.json());
            int avisosARevisar = 0;
            for (JsonNode elemento : extraccion.json().path("elementos")) {
                Casado casado = tipo.casar(elemento, new ContextoEntrada(null, null));
                ObjectNode propuesta = informe.withArray("propuestas").addObject();
                propuesta.put("titulo", casado.titulo());
                propuesta.set("datos", casado.datos());
                propuesta.set("avisos", mapper.valueToTree(casado.avisos()));
                avisosARevisar += (int) casado.avisos().stream().filter(aviso -> aviso.revisar()).count();
            }
            Files.writeString(salida.resolve(nombre + ".json"), informe.toPrettyString());

            Double importe = precios == null ? null : CosteIa.importe(precios, extraccion.uso());
            total += importe == null ? 0 : importe;
            System.out.printf(Locale.ROOT, "%-40s %5.1f s  %6d entrada  %5d salida  %s  %d pieles  %d avisos a revisar%n",
                    nombre, extraccion.uso().segundos(), extraccion.uso().entrada(), extraccion.uso().salida(),
                    importe == null ? "(sin precio en el yml)" : String.format(Locale.ROOT, "%.4f $", importe),
                    extraccion.json().path("elementos").size(), avisosARevisar);
        }
        System.out.printf(Locale.ROOT, "=== total: %.4f $ · resultados en %s ===%n%n", total, salida.toAbsolutePath());
    }

    private static boolean legible(Path fichero) {
        return fichero.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(pdf|jpe?g|png|webp|gif)$");
    }

    private static String mime(String nombre) {
        String minusculas = nombre.toLowerCase(Locale.ROOT);
        if (minusculas.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (minusculas.endsWith(".png")) {
            return "image/png";
        }
        if (minusculas.endsWith(".webp")) {
            return "image/webp";
        }
        return minusculas.endsWith(".gif") ? "image/gif" : "image/jpeg";
    }
}
