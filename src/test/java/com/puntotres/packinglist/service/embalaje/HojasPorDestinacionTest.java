package com.puntotres.packinglist.service.embalaje;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.puntotres.packinglist.model.DatosHojaEmbalaje;
import com.puntotres.packinglist.model.DatosHojaEmbalaje.DestinacionHoja;

/** Solo AMI se parte, y cada hoja se lleva sus pedidos y sus líneas de reparto. */
class HojasPorDestinacionTest {

    private static final DestinacionHoja CHINA = new DestinacionHoja("CHINA", "07704 CH", 40);
    private static final DestinacionHoja JAPAN = new DestinacionHoja("JAPAN", "08997 JP", 7);
    private static final DestinacionHoja CHINA_2 = new DestinacionHoja("china ", "09005 CH", 10);

    @Test
    void amiSaleConUnaHojaPorDestinacion() {
        DatosHojaEmbalaje datos = hoja("AMI", List.of(CHINA, JAPAN, CHINA_2),
                "4 CAJAS X 10 BOLSOS: 40 - CHINA\n1 CAJA X 7 BOLSOS: 7 - japan\n\n1 CAJA X 10 BOLSOS: 10 - China");

        List<DatosHojaEmbalaje> hojas = HojasPorDestinacion.de(datos);

        assertEquals(2, hojas.size());
        assertEquals(datos.conDestinaciones(List.of(CHINA, CHINA_2),
                "4 CAJAS X 10 BOLSOS: 40 - CHINA\n1 CAJA X 10 BOLSOS: 10 - China"), hojas.get(0));
        assertEquals(datos.conDestinaciones(List.of(JAPAN), "1 CAJA X 7 BOLSOS: 7 - japan"), hojas.get(1));
        assertEquals("Info embalaje AMI 270 ULL027 001 JAPAN.docx", InfoEmbalajeDocBuilder.nombreFichero(hojas.get(1)));
        assertEquals("Info embalaje AMI 270 ULL027 001.docx", InfoEmbalajeDocBuilder.nombreFichero(datos));
    }

    @Test
    void sinVariasDestinacionesOConOtroClienteLaHojaNoSeToca() {
        DatosHojaEmbalaje apc = hoja("APC", List.of(CHINA, JAPAN), "");
        DatosHojaEmbalaje una = hoja("AMI", List.of(CHINA), "");
        DatosHojaEmbalaje ninguna = hoja("AMI", List.of(), "");

        assertEquals(List.of(apc), HojasPorDestinacion.de(apc));
        assertEquals(List.of(una), HojasPorDestinacion.de(una));
        assertEquals(List.of(ninguna), HojasPorDestinacion.de(ninguna));
    }

    private static DatosHojaEmbalaje hoja(String cliente, List<DestinacionHoja> destinaciones, String reparto) {
        return new DatosHojaEmbalaje(cliente, cliente, "SS27", "Sweet Bag", 270, "", LocalDate.of(2026, 12, 24),
                "ULL027", "001", "NEGRO", "CANDY", "ULL027", "60x40x40", 10, "", "", "", destinaciones, reparto,
                "OJO", "");
    }
}
