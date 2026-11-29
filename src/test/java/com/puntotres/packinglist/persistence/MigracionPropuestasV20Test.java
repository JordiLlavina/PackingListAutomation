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
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * La V20 (los tipos de la app de modelos, la orden directa y el MCP) solo
 * añade: una base llevada hasta la V19, con una entrada y su propuesta, las
 * conserva. Las entradas que ya había quedan sin solicitante conocido y no son
 * directas —nadie pidió enviarlas sin revisar—, y un token de Claude no se
 * puede repetir.
 */
class MigracionPropuestasV20Test {

    @Test
    void loGuardadoSigueAhiYLasEntradasViejasNoSonDirectas() throws Exception {
        String url = "jdbc:h2:mem:migracion-v20-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        Flyway.configure().dataSource(url, "sa", "").target("19").load().migrate();
        Timestamp ahora = Timestamp.valueOf(LocalDateTime.of(2026, 11, 29, 9, 0));
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            ejecutar(conexion, """
                    insert into entrada_propuesta (canal, asunto, recibida, estado, intentos)
                    values ('CORREO', 'MIG20 scheda', ?, 'LEIDA', 0)""", ahora);
            long entrada = unLong(conexion, "select id from entrada_propuesta where asunto = 'MIG20 scheda'");
            ejecutar(conexion, """
                    insert into propuesta (entrada_id, tipo, estado, titulo, datos, avisos, creada)
                    values (?, 'FICHA_PIEL', 'PENDIENTE', 'MIG20 napa', '{}', '[]', ?)""", entrada, ahora);
        }

        Flyway.configure().dataSource(url, "sa", "").load().migrate();

        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            assertEquals(1, unLong(conexion, "select count(*) from propuesta where titulo = 'MIG20 napa'"),
                    "la propuesta que había sigue pendiente en la bandeja");
            assertEquals(1, unLong(conexion, """
                    select count(*) from entrada_propuesta
                    where asunto = 'MIG20 scheda' and directa = false and solicitante_id is null"""),
                    "la entrada que había no es directa ni tiene solicitante conocido");

            try (ResultSet tablas = conexion.getMetaData().getTables(null, null, "TOKEN_CLAUDE", null)) {
                assertTrue(tablas.next(), "falta la tabla de los tokens de Claude");
            }
            ejecutar(conexion, """
                    insert into usuario (nombre, login, rol, activo, fecha_alta)
                    values ('Mig Veinte', 'mig20', 'DESPACHO', true, ?)""", ahora);
            long usuario = unLong(conexion, "select id from usuario where login = 'mig20'");
            token(conexion, usuario, "PC de Mig", "a".repeat(64), ahora);
            assertThrows(SQLException.class, () -> token(conexion, usuario, "Otro PC", "a".repeat(64), ahora),
                    "dos tokens con el mismo resumen no conviven");
            assertThrows(SQLException.class, () -> ejecutar(conexion,
                    "update entrada_propuesta set solicitante_id = ? where asunto = 'MIG20 scheda'", usuario + 999),
                    "el solicitante tiene que ser un usuario que exista");
        }
    }

    private static void token(Connection conexion, long usuario, String nombre, String resumen, Timestamp cuando)
            throws SQLException {
        ejecutar(conexion, "insert into token_claude (usuario_id, nombre, token_hash, creado) values (?, ?, ?, ?)",
                usuario, nombre, resumen, cuando);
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
