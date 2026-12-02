package com.asistencia.backend.scheduler;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.Incidencia;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.IncidenciaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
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

    @Autowired
    private com.asistencia.backend.services.FeriadoService feriadoService;

    // Se ejecuta cada 30 minutos (RF15, RF16)
    // Revisa los turnos de ayer y de hoy usando fecha y hora completas, para que los turnos
    // que cruzan la medianoche (ej. 19:00 a 07:00 o 23:00 a 07:00) se evalúen correctamente.
    @Scheduled(cron = "0 0/30 * * * ?")
    public void detectarFaltasYTardanzas() {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDate hoy = ahora.toLocalDate();

        for (LocalDate fecha : List.of(hoy.minusDays(1), hoy)) {
            for (AsignacionTurno asignacion : asignacionRepository.findByFecha(fecha)) {
                // Los trabajadores dados de baja o desactivados no generan faltas ni alertas
                Usuario usuario = asignacion.getUsuario();
                if (Boolean.TRUE.equals(usuario.getEliminado()) || !Boolean.TRUE.equals(usuario.getActivo())) {
                    continue;
                }
                procesarAsignacion(asignacion, fecha, ahora);
            }
        }
    }

    private void procesarAsignacion(AsignacionTurno asignacion, LocalDate fecha, LocalDateTime ahora) {
        Turno turno = asignacion.getTurno();
        LocalDateTime inicio = LocalDateTime.of(fecha, turno.getHoraInicio());
        LocalDateTime fin = inicio.plusMinutes(turno.duracionMinutos()); // soporta cruce de medianoche y turnos de 24 h

        // Asistencia de este turno, o el registro de día completo (vacaciones, licencias...)
        Optional<Asistencia> asistenciaOpt = asistenciaRepository.asistenciaDeTurno(asignacion);
        // Día justificado de antemano (vacaciones, descanso médico, licencia...): no es falta ni genera alertas
        if (asistenciaOpt.isPresent() && "JUSTIFICADO".equalsIgnoreCase(asistenciaOpt.get().getEstado())
                && asistenciaOpt.get().getHoraEntrada() == null) {
            return;
        }
        boolean sinEntrada = asistenciaOpt.isEmpty() || asistenciaOpt.get().getHoraEntrada() == null;

        // Feriado: quien no viene lo goza (sale "F" en el tareo); no se registra falta ni alerta de inasistencia
        if (sinEntrada && feriadoService.esFeriado(fecha)) {
            return;
        }

        // RF16: Alertar si pasaron 2 horas desde el inicio del turno (y aún está en curso) sin marcar entrada
        if (sinEntrada && ahora.isAfter(inicio.plusHours(2)) && !ahora.isAfter(fin)) {
            crearIncidenciaUnica(asignacion, inicio, fin, "FALTA_O_TARDANZA_GRAVE",
                    "El empleado no registró entrada tras 2 horas de iniciar el turno.");
        }

        // RF16: Alertar si pasó 1 hora desde el fin del turno y no marcó salida
        if (!sinEntrada && asistenciaOpt.get().getHoraSalida() == null && ahora.isAfter(fin.plusHours(1))) {
            crearIncidenciaUnica(asignacion, inicio, fin, "SALIDA_NO_MARCADA",
                    "El empleado registró entrada pero no marcó salida tras finalizar su turno.");
        }

        // RF15: Al concluir el turno (+30 min), si nunca marcó, registrar físicamente la FALTA
        if (asistenciaOpt.isEmpty() && ahora.isAfter(fin.plusMinutes(30))) {
            registrarFaltaFisica(asignacion, inicio, fin, fecha,
                    "Inasistencia automática registrada por el sistema al concluir el turno.");
        }
    }

    private void registrarFaltaFisica(AsignacionTurno asignacion, LocalDateTime inicio, LocalDateTime fin, LocalDate fecha, String motivo) {
        Asistencia falta = new Asistencia();
        falta.setUsuario(asignacion.getUsuario());
        falta.setFecha(fecha);
        falta.setAsignacion(asignacion);
        falta.setEstado("FALTA");
        falta.setMotivoJustificacion(motivo);
        asistenciaRepository.save(falta);

        crearIncidenciaUnica(asignacion, inicio, fin, "INASISTENCIA_CONFIRMADA", motivo);
    }

    // Evita duplicar incidencias del mismo tipo para el mismo turno (consulta directa, sin cargar toda la tabla)
    private void crearIncidenciaUnica(AsignacionTurno asignacion, LocalDateTime inicio, LocalDateTime fin, String tipo, String descripcion) {
        boolean existe = incidenciaRepository.existsByUsuarioAndTipoAndFechaReporteBetween(
                asignacion.getUsuario(), tipo, inicio, fin.plusDays(1));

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
