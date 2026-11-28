package com.puntotres.packinglist.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * La V19 añade las tablas del centro de propuestas de la IA sin tocar nada de
 * lo guardado: una base llevada hasta la V18, con una piel en la biblioteca,
 * la conserva. Y ancla la regla que impide leer dos veces el mismo correo:
 * {@code id_mensaje} es único, pero las entradas que no vienen de un correo
 * (sin {@code id_mensaje}) conviven.
 */
class MigracionPropuestasTest {

    private static final List<String> TABLAS = List.of("ENTRADA_PROPUESTA", "DOCUMENTO_ENTRADA", "PROPUESTA",
            "PROPUESTA_DOCUMENTO", "LLAMADA_IA", "AJUSTE_MODELO_IA", "MODELO_IA_DETECTADO");

    @Test
    void lasTablasDeLasPropuestasSeCreanYLoGuardadoSigueAhi() throws Exception {
        String url = "jdbc:h2:mem:migracion-v19-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        Flyway.configure().dataSource(url, "sa", "").target("18").load().migrate();
        Timestamp ahora = Timestamp.valueOf(LocalDateTime.of(2026, 11, 28, 9, 0));
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            ejecutar(conexion, "insert into proveedor (nombre, fecha_actualizacion) values (?, ?)",
                    "MIG19 CONCERIA", ahora);
            long proveedor = unLong(conexion, "select id from proveedor where nombre = 'MIG19 CONCERIA'");
            ejecutar(conexion, """
                    insert into ficha_piel (proveedor_id, nombre, origen, fecha_alta, fecha_actualizacion)
                    values (?, ?, ?, ?, ?)""", proveedor, "MIG19 NAPA", "MANUAL", ahora, ahora);
        }

        Flyway.configure().dataSource(url, "sa", "").load().migrate();

        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            for (String tabla : TABLAS) {
                try (ResultSet tablas = conexion.getMetaData().getTables(null, null, tabla, null)) {
                    assertTrue(tablas.next(), "falta la tabla " + tabla);
                }
            }
            assertEquals(1, unLong(conexion, "select count(*) from ficha_piel where nombre = 'MIG19 NAPA'"),
                    "la piel que había sigue en la biblioteca");

            entrada(conexion, "CORREO", "<uno@propuestas.test>", ahora);
            assertThrows(SQLException.class, () -> entrada(conexion, "CORREO", "<uno@propuestas.test>", ahora),
                    "el mismo correo no entra dos veces");
            entrada(conexion, "FICHERO", null, ahora);
            entrada(conexion, "FICHERO", null, ahora);
            assertEquals(3, unLong(conexion, "select count(*) from entrada_propuesta"),
                    "las entradas que no vienen de un correo no chocan entre sí");
        }
    }

    private static void entrada(Connection conexion, String canal, String idMensaje, Timestamp cuando)
            throws SQLException {
        ejecutar(conexion, """
                insert into entrada_propuesta (canal, id_mensaje, recibida, estado, intentos)
                values (?, ?, ?, ?, ?)""", canal, idMensaje, cuando, "PENDIENTE", 0);
    }

    private static void ejecutar(Connection conexion, String sql, Object... valores) throws SQLException {
        try (PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            for (int i = 0; i < valores.length; i++) {
                sentencia.setObject(i + 1, valores[i]);
            }
            sentencia.executeUpdate();
        }
    }

    private static long unLong(Connection conexion, String sql) throws SQLException {
        try (ResultSet filas = conexion.createStatement().executeQuery(sql)) {
            filas.next();
            return filas.getLong(1);
        }
    }
}
