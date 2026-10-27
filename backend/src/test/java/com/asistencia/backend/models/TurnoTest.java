package com.asistencia.backend.models;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

// Duración de turnos diurnos, nocturnos (cruzan la medianoche) y de 24 horas
class TurnoTest {

    private Turno turno(int inicio, int fin) {
        Turno t = new Turno();
        t.setHoraInicio(LocalTime.of(inicio, 0));
        t.setHoraFin(LocalTime.of(fin, 0));
        return t;
    }

    @Test
    void turnoDiurnoTerminaElMismoDia() {
        Turno manana = turno(7, 15);
        assertFalse(manana.cruzaMedianoche());
        assertEquals(8 * 60, manana.duracionMinutos());
    }

    @Test
    void turnoNocturnoCruzaLaMedianoche() {
        Turno noche = turno(19, 7);
        assertTrue(noche.cruzaMedianoche());
        assertEquals(12 * 60, noche.duracionMinutos());
    }

    @Test
    void turnoConInicioIgualAlFinDura24Horas() {
        Turno rotativo = turno(7, 7);
        assertTrue(rotativo.cruzaMedianoche());
        assertEquals(24 * 60, rotativo.duracionMinutos());
    }
}
