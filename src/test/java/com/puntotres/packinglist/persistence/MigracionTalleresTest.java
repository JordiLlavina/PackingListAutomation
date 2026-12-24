package com.puntotres.packinglist.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * La V24 sobre una base llevada hasta la V23: en las hojas guardadas la
 * etiqueta interior vacía pasa a decir lo que se imprimió («no lleva»), y lo
 * demás se queda como estaba. Las hojas de Tánger y Fez pasan a ser de C&C
 * Leather y Sweet Bag, los nombres de la lista.
 */
class MigracionTalleresTest {

    @Test
    void lasHojasAntiguasConservanLoQueSeImprimio() throws Exception {
        String url = "jdbc:h2:mem:migracion-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        Flyway.configure().dataSource(url, "sa", "").target("23").load().migrate();
        String relleno = "ñ".repeat(20_000);
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            insertar(conexion, 1, "{\"etiquetaInterior\":\"\",\"bolsaTela\":\"\",\"comentarios\":\"" + relleno + "\"}");
            insertar(conexion, 2, "{\"etiquetaInterior\":\"PARIS\"}");
        }
        Flyway.configure().dataSource(url, "sa", "").load().migrate();
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            ResultSet hojas = conexion.createStatement()
                    .executeQuery("select datos from hoja_embalaje order by numero_envio");
            hojas.next();
            assertEquals("{\"etiquetaInterior\":\"NO lleva\",\"bolsaTela\":\"\",\"comentarios\":\"" + relleno + "\"}",
                    hojas.getString(1));
            hojas.next();
            assertEquals("{\"etiquetaInterior\":\"PARIS\"}", hojas.getString(1));
            ResultSet talleres = conexion.createStatement().executeQuery("select count(*) from taller where activo");
            talleres.next();
            assertEquals(4, talleres.getInt(1));
        }
    }

    @Test
    void lasHojasDeTangerYFezPasanASusTalleresYNoSeTocaLoImpreso() throws Exception {
        String url = "jdbc:h2:mem:migracion-" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        Flyway.configure().dataSource(url, "sa", "").target("23").load().migrate();
        String[] antes = {"TÁNGER", "Tanger ", "fez", "Ubrique"};
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            for (int i = 0; i < antes.length; i++) {
                insertar(conexion, i + 1, "{\"taller\":\"" + antes[i] + "\"}");
                try (PreparedStatement cambio = conexion
                        .prepareStatement("update hoja_embalaje set taller = ? where numero_envio = ?")) {
                    cambio.setString(1, antes[i]);
                    cambio.setInt(2, i + 1);
                    cambio.executeUpdate();
                }
            }
        }
        Flyway.configure().dataSource(url, "sa", "").load().migrate();
        String[] despues = {"C&C Leather", "C&C Leather", "Sweet Bag", "Ubrique"};
        try (Connection conexion = DriverManager.getConnection(url, "sa", "")) {
            ResultSet hojas = conexion.createStatement()
                    .executeQuery("select taller, datos from hoja_embalaje order by numero_envio");
            for (int i = 0; i < antes.length; i++) {
                hojas.next();
                assertEquals(despues[i], hojas.getString(1));
                assertEquals("{\"taller\":\"" + antes[i] + "\"}", hojas.getString(2));
            }
        }
    }

    private static void insertar(Connection conexion, int numero, String datos) throws Exception {
        try (PreparedStatement insercion = conexion.prepareStatement("""
                insert into hoja_embalaje (cliente, temporada, numero_envio, referencia, codigo_color, fecha, datos)
                values ('APC', 'S27', ?, 'R', 'C', current_timestamp, ?)""")) {
            insercion.setInt(1, numero);
            insercion.setString(2, datos);
            insercion.executeUpdate();
        }
    }
}
