package com.asistencia.backend.scheduler;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.Incidencia;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.IncidenciaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Component
public class AsistenciaScheduler {

    @Autowired
    private AsignacionTurnoRepository asignacionRepository;

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    // Se ejecuta cada 30 minutos
    @Scheduled(cron = "0 0/30 * * * ?")
    public void detectarFaltasYTardanzas() {
        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();

        List<AsignacionTurno> asignacionesHoy = asignacionRepository.findByFecha(hoy);

        for (AsignacionTurno asignacion : asignacionesHoy) {
            Turno turno = asignacion.getTurno();
            Optional<Asistencia> asistenciaOpt = asistenciaRepository.findByUsuarioAndFecha(asignacion.getUsuario(), hoy);

            // RF16: Alertar si pasaron 2 horas desde el inicio del turno y no marcó entrada
            if (ahora.isAfter(turno.getHoraInicio().plusHours(2))) {
                if (asistenciaOpt.isEmpty() || asistenciaOpt.get().getHoraEntrada() == null) {
                    crearIncidenciaUnica(asignacion, "FALTA_O_TARDANZA_GRAVE", 
                        "El empleado no registró entrada tras 2 horas de iniciar el turno.");
                }
            }

            // RF16: Alertar si pasó 1 hora desde el fin del turno y no marcó salida
            if (ahora.isAfter(turno.getHoraFin().plusHours(1))) {
                if (asistenciaOpt.isPresent() && asistenciaOpt.get().getHoraEntrada() != null 
                    && asistenciaOpt.get().getHoraSalida() == null) {
                    crearIncidenciaUnica(asignacion, "SALIDA_NO_MARCADA", 
                        "El empleado registró entrada pero no marcó salida tras finalizar su turno.");
                }
            }
        }
    }

    private void crearIncidenciaUnica(AsignacionTurno asignacion, String tipo, String descripcion) {
        // Evitar duplicar incidencias del mismo tipo para el mismo usuario el mismo día
        // Idealmente consultar a BD si ya existe una incidencia de este tipo hoy, pero lo haremos verificando las de hoy.
        // Simplificado: Buscamos incidencias para ese usuario.
        boolean existe = incidenciaRepository.findAll().stream()
            .anyMatch(i -> i.getUsuario().getId().equals(asignacion.getUsuario().getId()) 
                        && i.getFechaReporte().toLocalDate().equals(LocalDate.now())
                        && i.getTipo().equals(tipo));

        if (!existe) {
            Incidencia incidencia = new Incidencia();
            incidencia.setUsuario(asignacion.getUsuario());
            incidencia.setFechaReporte(LocalDateTime.now());
            incidencia.setTipo(tipo);
            incidencia.setDescripcion(descripcion);
            incidenciaRepository.save(incidencia);
        }
    }
}
