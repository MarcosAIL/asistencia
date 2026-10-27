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

    // Se ejecuta cada 30 minutos (RF15, RF16)
    @Scheduled(cron = "0 0/30 * * * ?")
    public void detectarFaltasYTardanzas() {
        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();

        // 1. Procesar asignaciones de hoy
        List<AsignacionTurno> asignacionesHoy = asignacionRepository.findByFecha(hoy);

        for (AsignacionTurno asignacion : asignacionesHoy) {
            Turno turno = asignacion.getTurno();
            boolean esNocturno = Boolean.TRUE.equals(turno.getEsNocturno()) || turno.getHoraFin().isBefore(turno.getHoraInicio());
            Optional<Asistencia> asistenciaOpt = asistenciaRepository.findByUsuarioAndFecha(asignacion.getUsuario(), hoy);

            // RF16: Alertar si pasaron 2 horas desde el inicio del turno y no marcó entrada
            if (ahora.isAfter(turno.getHoraInicio().plusHours(2))) {
                if (asistenciaOpt.isEmpty() || asistenciaOpt.get().getHoraEntrada() == null) {
                    crearIncidenciaUnica(asignacion, "FALTA_O_TARDANZA_GRAVE", 
                        "El empleado no registró entrada tras 2 horas de iniciar el turno.");
                }
            }

            // Para turnos diurnos (que culminan hoy):
            if (!esNocturno) {
                // RF16: Alertar si pasó 1 hora desde el fin del turno y no marcó salida
                if (ahora.isAfter(turno.getHoraFin().plusHours(1))) {
                    if (asistenciaOpt.isPresent() && asistenciaOpt.get().getHoraEntrada() != null 
                        && asistenciaOpt.get().getHoraSalida() == null) {
                        crearIncidenciaUnica(asignacion, "SALIDA_NO_MARCADA", 
                            "El empleado registró entrada pero no marcó salida tras finalizar su turno.");
                    }
                }

                // RF15: Al concluir el turno (+30 min), si nunca marcó entrada, registrar físicamente FALTA
                if (ahora.isAfter(turno.getHoraFin().plusMinutes(30))) {
                    if (asistenciaOpt.isEmpty()) {
                        registrarFaltaFisica(asignacion, hoy, "Inasistencia automática registrada por el sistema al concluir el turno diurno.");
                    }
                }
            }
        }

        // 2. Procesar turnos nocturnos de ayer que culminan hoy
        LocalDate ayer = hoy.minusDays(1);
        List<AsignacionTurno> asignacionesAyer = asignacionRepository.findByFecha(ayer);

        for (AsignacionTurno asignacionAyer : asignacionesAyer) {
            Turno turnoAyer = asignacionAyer.getTurno();
            boolean esNocturno = Boolean.TRUE.equals(turnoAyer.getEsNocturno()) || turnoAyer.getHoraFin().isBefore(turnoAyer.getHoraInicio());
            if (esNocturno) {
                Optional<Asistencia> asistenciaOptAyer = asistenciaRepository.findByUsuarioAndFecha(asignacionAyer.getUsuario(), ayer);

                // Si concluyó el turno en la mañana de hoy (+30 min) y no marcó asistencia
                if (ahora.isAfter(turnoAyer.getHoraFin().plusMinutes(30))) {
                    if (asistenciaOptAyer.isEmpty()) {
                        registrarFaltaFisica(asignacionAyer, ayer, "Inasistencia automática registrada por el sistema al concluir el turno nocturno.");
                    }
                }

                // RF16 para turno nocturno: alertar si pasó 1 hora de horaFin y no marcó salida
                if (ahora.isAfter(turnoAyer.getHoraFin().plusHours(1))) {
                    if (asistenciaOptAyer.isPresent() && asistenciaOptAyer.get().getHoraEntrada() != null
                        && asistenciaOptAyer.get().getHoraSalida() == null) {
                        crearIncidenciaUnica(asignacionAyer, "SALIDA_NO_MARCADA",
                            "El empleado en turno nocturno registró entrada pero no marcó salida tras finalizar su turno.");
                    }
                }
            }
        }
    }

    private void registrarFaltaFisica(AsignacionTurno asignacion, LocalDate fecha, String motivo) {
        Asistencia falta = new Asistencia();
        falta.setUsuario(asignacion.getUsuario());
        falta.setFecha(fecha);
        falta.setEstado("FALTA");
        falta.setMotivoJustificacion(motivo);
        asistenciaRepository.save(falta);

        crearIncidenciaUnica(asignacion, "INASISTENCIA_CONFIRMADA", motivo);
    }

    private void crearIncidenciaUnica(AsignacionTurno asignacion, String tipo, String descripcion) {
        // Evitar duplicar incidencias del mismo tipo para el mismo usuario el mismo día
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
            incidencia.setResuelta(false);
            incidenciaRepository.save(incidencia);
        }
    }
}
