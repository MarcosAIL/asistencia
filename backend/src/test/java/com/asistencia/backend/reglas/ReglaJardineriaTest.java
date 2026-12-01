package com.asistencia.backend.reglas;

import com.asistencia.backend.models.Area;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

// RN-03: Régimen fijo de Jardinería (turno mañana exclusivo y descanso dominical)
class ReglaJardineriaTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 10, 26);
    private static final LocalDate DOMINGO = LocalDate.of(2026, 11, 1);

    // Trabajador con un área de trabajo del nombre indicado (null = sin áreas)
    private Usuario usuario(String area) {
        Usuario u = new Usuario("op1", "x", "Juan", "Pérez", "12345678", null);
        if (area != null) {
            Area a = new Area();
            a.setNombre(area);
            u.getAreas().add(a);
        }
        return u;
    }

    private Turno turno(String nombre, int inicio, int fin, boolean nocturno) {
        Turno t = new Turno();
        t.setNombre(nombre);
        t.setHoraInicio(LocalTime.of(inicio, 0));
        t.setHoraFin(LocalTime.of(fin, 0));
        t.setEsNocturno(nocturno);
        return t;
    }

    private final Turno manana = turno("Turno Mañana", 7, 15, false);
    private final Turno tarde = turno("Turno Tarde", 13, 21, false);
    private final Turno noche = turno("Turno Noche", 19, 7, true);

    @Test
    void detectaJardineroSinImportarTildesNiMayusculas() {
        assertTrue(ReglaJardineria.esJardinero(usuario("Jardinería y Áreas Verdes")));
        assertTrue(ReglaJardineria.esJardinero(usuario("JARDINERIA")));
        assertFalse(ReglaJardineria.esJardinero(usuario("Limpieza Hospitalaria")));
        assertFalse(ReglaJardineria.esJardinero(usuario(null)));
    }

    @Test
    void jardineroEnTurnoMananaEntreSemanaEsValido() {
        assertNull(ReglaJardineria.validarAsignacion(usuario("Jardinería y Áreas Verdes"), manana, LUNES));
    }

    @Test
    void jardineroNoPuedeTenerTurnoTardeNiNoche() {
        Usuario jardinero = usuario("Jardinería y Áreas Verdes");
        assertNotNull(ReglaJardineria.validarAsignacion(jardinero, tarde, LUNES));
        assertNotNull(ReglaJardineria.validarAsignacion(jardinero, noche, LUNES));
    }

    @Test
    void jardineroNoTrabajaDomingoNiEnTurnoManana() {
        String rechazo = ReglaJardineria.validarAsignacion(usuario("Jardinería y Áreas Verdes"), manana, DOMINGO);
        assertNotNull(rechazo);
        assertTrue(rechazo.contains("domingo"));
    }

    @Test
    void otrasCategoriasNoSeVenAfectadas() {
        Usuario limpieza = usuario("Limpieza Hospitalaria");
        assertNull(ReglaJardineria.validarAsignacion(limpieza, noche, DOMINGO));
        assertNull(ReglaJardineria.validarAsignacion(limpieza, tarde, LUNES));
    }
}
