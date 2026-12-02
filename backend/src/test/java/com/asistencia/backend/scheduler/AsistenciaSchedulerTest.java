package com.asistencia.backend.scheduler;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Incidencia;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.IncidenciaRepository;
import com.asistencia.backend.services.FeriadoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// RF15/RF16: alertas y faltas automáticas
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AsistenciaSchedulerTest {

    @Mock AsignacionTurnoRepository asignacionRepository;
    @Mock AsistenciaRepository asistenciaRepository;
    @Mock IncidenciaRepository incidenciaRepository;
    @Mock FeriadoService feriadoService;

    @InjectMocks AsistenciaScheduler scheduler;

    @BeforeEach
    void setUp() {
        Usuario operario = new Usuario("op1", "x", "Juan", "Pérez", "12345678", null);
        operario.setId(1L);
        operario.setActivo(true);
        operario.setEliminado(false);
        // Turno de hoy que empezó hace 3 horas y dura 8: ya pasaron las 2 horas sin marcar
        // (de madrugada el turno empezó ayer: se usa la fecha real del inicio)
        LocalDateTime inicio = LocalDateTime.now().minusHours(3).withSecond(0).withNano(0);
        Turno turno = new Turno();
        turno.setHoraInicio(inicio.toLocalTime());
        turno.setHoraFin(inicio.toLocalTime().plusHours(8));
        AsignacionTurno asig = new AsignacionTurno();
        asig.setUsuario(operario);
        asig.setTurno(turno);
        asig.setFecha(inicio.toLocalDate());
        when(asignacionRepository.findByFecha(any())).thenReturn(List.of());
        when(asignacionRepository.findByFecha(inicio.toLocalDate())).thenReturn(List.of(asig));
        when(asistenciaRepository.asistenciaDeTurno(any())).thenReturn(Optional.empty());
    }

    @Test
    void sinMarcarTrasDosHorasGeneraAlerta() {
        when(feriadoService.esFeriado(any())).thenReturn(false);

        scheduler.detectarFaltasYTardanzas();

        ArgumentCaptor<Incidencia> captor = ArgumentCaptor.forClass(Incidencia.class);
        verify(incidenciaRepository).save(captor.capture());
        assertEquals("FALTA_O_TARDANZA_GRAVE", captor.getValue().getTipo());
    }

    @Test
    void enFeriadoNoHayAlertaDeFalta() {
        when(feriadoService.esFeriado(any())).thenReturn(true);

        scheduler.detectarFaltasYTardanzas();

        verify(incidenciaRepository, never()).save(any());
    }
}
