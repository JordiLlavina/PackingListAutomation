package com.puntotres.packinglist.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * La V23 quita «Construcción» y «Consumo piel» de las razones guardadas en
 * una base llevada hasta la V22: las demás razones se quedan en su orden, la
 * que se queda sin ninguna pasa a OTROS y ninguna modificación se pierde.
 */
class MigracionQuitarRazonesTest {

    @Test
    void lasDosRazonesDesaparecenYNingunaModificacionSePierde() throws Exception {
        String url = "jdbc:h2:mem:migracion-v23-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        Flyway.configure().dataSource(url, "sa", "").target("22").load().migrate();
        Map<String, String> esperado = new LinkedHashMap<>();
        esperado.put("CONSTRUCCION", "OTROS");
        esperado.put("CONSUMO_PIEL", "OTROS");
        esperado.put("CONSTRUCCION,CONSUMO_PIEL", "OTROS");
        esperado.put("CONSTRUCCION,MANO_OBRA,CONSUMO_PIEL,REFUERZOS", "MANO_OBRA,REFUERZOS");
        esperado.put("MEDIDAS_PATRONES,CONSTRUCCION", "MEDIDAS_PATRONES");
        esperado.put("CONSUMO_PIEL,OTROS", "OTROS");
        esperado.put("MANO_OBRA,TROQUELES", "MANO_OBRA,TROQUELES");
        esperado.put(null, null);
        Map<Long, String> porId = new LinkedHashMap<>();
        Timestamp cuando = Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 9, 0));
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            ejecutar(conexion, """
                    insert into modelo (cliente, codigo, nombre, tipo, etapa, fecha_etapa, fecha_actualizacion)
                    values (?, ?, ?, ?, ?, ?, ?)""", "MIG23", "V23", "CANDY", "BOLSO", "PRODUCCION", cuando, cuando);
            long modelo = Long.parseLong(uno(conexion, "select id from modelo where cliente = 'MIG23'"));
            for (Map.Entry<String, String> caso : esperado.entrySet()) {
                ejecutar(conexion, """
                        insert into modificacion (modelo_id, direccion, tipo_cambio, estado, creada_en)
                        values (?, 'TALLER_A_DESPACHO', ?, 'NUEVA', ?)""", modelo, caso.getKey(), cuando);
                porId.put(Long.parseLong(uno(conexion, "select max(id) from modificacion")), caso.getValue());
            }
        }

        Flyway.configure().dataSource(url, "sa", "").load().migrate();

        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            for (Map.Entry<Long, String> caso : porId.entrySet()) {
                assertEquals(caso.getValue(),
                        uno(conexion, "select tipo_cambio from modificacion where id = " + caso.getKey()));
            }
        }
    }

    private static String uno(Connection conexion, String sql) throws SQLException {
        try (ResultSet filas = conexion.createStatement().executeQuery(sql)) {
            assertTrue(filas.next());
            return filas.getString(1);
        }
    }

    private static void ejecutar(Connection conexion, String sql, Object... parametros) throws SQLException {
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                sentencia.setObject(i + 1, parametros[i]);
            }
            sentencia.executeUpdate();
        }
    }
}
