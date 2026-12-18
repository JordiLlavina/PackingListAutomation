package com.puntotres.packinglist.service.expediciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.service.expediciones.BuscadorArticulos.Sugerencia;

class BuscadorArticulosTest {

    private final BuscadorArticulos buscador = new BuscadorArticulos(List.of(
            new Sugerencia("F-PD1507", "PIQUETE D 18883/15 /LAITON VIBRE"),
            new Sugerencia("F-PD15", "PIQUETE PEQUEÑO"),
            new Sugerencia("XF-PD15", "OTRO"),
            new Sugerencia("R-HLA326", "HILO SERAFIL AMANN Nº40 CREMA"),
            new Sugerencia("R-HLAP4000", "HILO SERAFIL AMANN NEGRO"),
            new Sugerencia("R-PP00", "PAPEL BLANCO ( HOJA )")));

    private List<String> codigos(String consulta) {
        return buscador.buscar(consulta, 20).stream().map(Sugerencia::codigo).toList();
    }

    @Test
    void primeroElExactoLuegoLosQueEmpiezanYLuegoLosQueContienen() {
        assertEquals(List.of("F-PD15", "F-PD1507", "XF-PD15"), codigos("f-pd15"));
    }

    @Test
    void sinGuionesNiPuntosTambienLoEncuentra() {
        assertEquals(List.of("F-PD1507"), codigos("fpd150"));
    }

    @Test
    void porPalabrasDeLaDenominacionSinAcentosNiMayusculas() {
        assertEquals(List.of("R-HLA326", "R-HLAP4000"), codigos("serafil amann"));
        assertEquals(List.of("F-PD15"), codigos("pequeno"));
        assertEquals(List.of("R-HLA326"), codigos("crema amann"));
    }

    @Test
    void respetaElMaximoYUnaConsultaVaciaNoDaNada() {
        List<Sugerencia> muchos = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            muchos.add(new Sugerencia("A" + i, "x"));
        }
        assertEquals(20, new BuscadorArticulos(muchos).buscar("a", 20).size());
        assertTrue(codigos("  ").isEmpty());
    }

    @Test
    void elCodigoExactoSinMirarMayusculasDevuelveElDelCatalogo() {
        assertEquals(Optional.of("R-PP00"), buscador.codigoExacto(" r-pp00 "));
        assertEquals(Optional.empty(), buscador.codigoExacto("r-pp0"));
    }
}
