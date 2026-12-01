package com.asistencia.backend.reglas;

import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.text.Normalizer;

/**
 * RN-03: Régimen fijo del personal de Jardinería.
 * Trabaja exclusivamente en turno de mañana y descansa obligatoriamente los domingos (sin excepción por justificación).
 */
public final class ReglaJardineria {

    public static final String DIA_DESCANSO = "DOMINGO";
    private static final LocalTime LIMITE_INICIO_MANANA = LocalTime.NOON;

    private ReglaJardineria() {
    }

    // Se identifica por sus áreas de trabajo: alguna se llama "Jardinería", "Jardines"... (sin depender de tildes o mayúsculas)
    public static boolean esJardinero(Usuario usuario) {
        if (usuario == null || usuario.getAreas() == null) {
            return false;
        }
        return usuario.getAreas().stream().anyMatch(a -> a != null && a.getNombre() != null
                && Normalizer.normalize(a.getNombre(), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .toLowerCase()
                        .contains("jardin"));
    }

    // Turno de mañana: diurno, termina el mismo día (no nocturno ni de 24 h) y empieza antes del mediodía
    public static boolean esTurnoManana(Turno turno) {
        return !Boolean.TRUE.equals(turno.getEsNocturno())
                && turno.getHoraFin().isAfter(turno.getHoraInicio())
                && turno.getHoraInicio().isBefore(LIMITE_INICIO_MANANA);
    }

    /**
     * Valida una asignación individual. Devuelve el mensaje de rechazo, o null si cumple la regla
     * (o si el trabajador no es jardinero).
     */
    public static String validarAsignacion(Usuario usuario, Turno turno, LocalDate fecha) {
        if (!esJardinero(usuario)) {
            return null;
        }
        if (fecha != null && fecha.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return "REGLA_JARDINERIA: " + usuario.getNombres() + " " + usuario.getApellidos()
                    + " pertenece al personal de Jardinería, cuyo descanso dominical es obligatorio. No se le pueden programar turnos los domingos (RN-03).";
        }
        if (!esTurnoManana(turno)) {
            return "REGLA_JARDINERIA: " + usuario.getNombres() + " " + usuario.getApellidos()
                    + " pertenece al personal de Jardinería y solo puede laborar en turno de mañana. El turno \""
                    + turno.getNombre() + "\" no está permitido (RN-03).";
        }
        return null;
    }
}
