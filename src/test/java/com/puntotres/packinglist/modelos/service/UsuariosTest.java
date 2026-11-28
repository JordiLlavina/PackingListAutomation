package com.puntotres.packinglist.modelos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.puntotres.packinglist.modelos.persistence.Rol;
import com.puntotres.packinglist.modelos.persistence.Usuario;
import com.puntotres.packinglist.modelos.persistence.UsuarioRepository;

/**
 * Los usuarios de la app de modelos. Cada test usa sus propios logins
 * ({@code t5-...}): la base de datos en memoria es la misma para toda la
 * suite.
 */
@SpringBootTest
class UsuariosTest {

    @Autowired
    private Usuarios usuarios;

    @Autowired
    private UsuarioRepository repositorio;

    @Test
    void crearUsuarioGuardaElHashYNoLaContrasena() {
        Usuario creado = usuarios.crear(new Usuarios.Alta("Pepa", "t5-pepa", "secreta", Rol.DESPACHO));

        Usuario guardado = repositorio.findById(creado.getId()).orElseThrow();
        assertNotEquals("secreta", guardado.getPasswordHash());
        assertTrue(new BCryptPasswordEncoder().matches("secreta", guardado.getPasswordHash()),
                "lo guardado es el hash BCrypt de la contraseña");
        assertEquals(Rol.DESPACHO, guardado.getRol());
        assertTrue(guardado.isActivo());
        assertNotNull(guardado.getFechaAlta());
    }

    @Test
    void unLoginRepetidoSeRechazaSinMirarMayusculas() {
        usuarios.crear(new Usuarios.Alta("Luis", "t5-luis", "uno", Rol.TALLER));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> usuarios.crear(new Usuarios.Alta("Otro Luis", "T5-LUIS", "dos", Rol.TALLER)));
        assertTrue(error.getMessage().startsWith("Ya hay un usuario con el login"), error.getMessage());
    }

    @Test
    void autenticarRechazaInactivosYContrasenaMala() {
        Usuario ana = usuarios.crear(new Usuarios.Alta("Ana", "t5-ana", "buena", Rol.DESPACHO));

        assertTrue(usuarios.autenticar("t5-ana", "buena").isPresent());
        assertFalse(usuarios.autenticar("t5-ana", "mala").isPresent());
        assertFalse(usuarios.autenticar("t5-nadie", "buena").isPresent());

        usuarios.cambiar(ana.getId(), null, null, false, null);
        assertFalse(usuarios.autenticar("t5-ana", "buena").isPresent(), "un usuario inactivo no entra");

        usuarios.cambiar(ana.getId(), null, null, true, "nueva");
        assertFalse(usuarios.autenticar("t5-ana", "buena").isPresent());
        assertTrue(usuarios.autenticar("t5-ana", "nueva").isPresent());
    }

    @Test
    void unaUrlPublicaDeLocalhostSeReconoceParaAvisar() {
        assertTrue(Usuarios.apuntaALocalhost("http://localhost:8080"));
        assertTrue(Usuarios.apuntaALocalhost("http://127.0.0.1:8080/"));
        assertTrue(Usuarios.apuntaALocalhost("HTTP://LOCALHOST"));
        assertFalse(Usuarios.apuntaALocalhost("https://modelos.puntotres.com"));
        assertFalse(Usuarios.apuntaALocalhost(null));
    }

    // --- El correo: con él se decide quién puede reenviar al buzón de propuestas ---

    @Test
    void elCorreoSeGuardaEnMinusculasYSePuedeQuitar() {
        Usuario creado = usuarios.crear(new Usuarios.Alta("Correo Uno", "t12-correo-uno", "p", Rol.DESPACHO),
                "  Uno@Propuestas.Test ");
        Long id = creado.getId();
        assertEquals("uno@propuestas.test", repositorio.findById(id).orElseThrow().getCorreo());

        usuarios.cambiar(id, "Correo Uno bis", null, null, null, null, null);
        assertEquals("uno@propuestas.test", repositorio.findById(id).orElseThrow().getCorreo(),
                "un correo que no llega no se toca");

        IllegalArgumentException malo = assertThrows(IllegalArgumentException.class,
                () -> usuarios.cambiar(id, null, null, null, null, "esto no es un correo", null));
        assertTrue(malo.getMessage().contains("esto no es un correo"), malo.getMessage());
        assertEquals("uno@propuestas.test", repositorio.findById(id).orElseThrow().getCorreo());

        usuarios.cambiar(id, null, null, null, null, "", null);
        assertEquals(null, repositorio.findById(id).orElseThrow().getCorreo(), "vacío lo quita");
    }

    @Test
    void dosUsuariosNoCompartenCorreo() {
        Usuario primero = usuarios.crear(new Usuarios.Alta("Correo Dos", "t12-correo-dos", "p", Rol.DESPACHO),
                "dos@propuestas.test");
        Usuario segundo = usuarios.crear(new Usuarios.Alta("Correo Tres", "t12-correo-tres", "p", Rol.DESPACHO));

        IllegalArgumentException repetido = assertThrows(IllegalArgumentException.class,
                () -> usuarios.cambiar(segundo.getId(), null, null, null, null, "DOS@propuestas.test", null));
        assertTrue(repetido.getMessage().contains("dos@propuestas.test"), repetido.getMessage());
        assertThrows(IllegalArgumentException.class, () -> usuarios.crear(
                new Usuarios.Alta("Correo Cuatro", "t12-correo-cuatro", "p", Rol.DESPACHO), "dos@propuestas.test"));
        assertFalse(repositorio.existsByLoginIgnoreCase("t12-correo-cuatro"),
                "un alta con el correo de otro no deja al usuario a medio crear");

        usuarios.cambiar(primero.getId(), null, null, null, null, "dos@propuestas.test", null);
        assertEquals("dos@propuestas.test", repositorio.findById(primero.getId()).orElseThrow().getCorreo(),
                "volver a poner el suyo no choca consigo mismo");
    }

    @Test
    void soloDespachoYAdminActivosPuedenReenviar() {
        Usuario despacho = usuarios.crear(new Usuarios.Alta("Reenvia Si", "t12-reenvia-si", "p", Rol.DESPACHO),
                "si@propuestas.test");
        usuarios.crear(new Usuarios.Alta("Reenvia Admin", "t12-reenvia-admin", "p", Rol.ADMIN),
                "admin@propuestas.test");
        usuarios.crear(new Usuarios.Alta("Reenvia Taller", "t12-reenvia-taller", "p", Rol.TALLER),
                "taller@propuestas.test");
        Usuario inactivo = usuarios.crear(new Usuarios.Alta("Reenvia Baja", "t12-reenvia-baja", "p", Rol.DESPACHO),
                "baja@propuestas.test");
        usuarios.cambiar(inactivo.getId(), null, null, false, null);

        assertEquals(despacho.getId(), usuarios.remitentePermitido("  SI@Propuestas.Test ").orElseThrow().getId(),
                "sin mirar mayúsculas ni espacios");
        assertTrue(usuarios.remitentePermitido("admin@propuestas.test").isPresent());
        assertTrue(usuarios.remitentePermitido("taller@propuestas.test").isEmpty(), "el taller no reenvía");
        assertTrue(usuarios.remitentePermitido("baja@propuestas.test").isEmpty(), "un usuario desactivado tampoco");
        assertTrue(usuarios.remitentePermitido("nadie@propuestas.test").isEmpty());
        assertTrue(usuarios.remitentePermitido(null).isEmpty());
        assertTrue(usuarios.remitentePermitido(" ").isEmpty());
    }
}
