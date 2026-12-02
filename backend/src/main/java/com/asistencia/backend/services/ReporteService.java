package com.asistencia.backend.services;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.response.ReporteDiarioDTO;
import com.asistencia.backend.payload.response.ReporteTareoDTO;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.ObservacionTareoRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Cálculo del tareo mensual (resumen de horas y grilla por días) y del reporte diario.
 * El cálculo en sí ({@link #calcularTareo}) no toca la base de datos, para poder probarlo con datos armados.
 */
@Service
public class ReporteService {

    public static final Map<String, String> NOMBRES_AUSENCIA = Map.of(
            "V", "Vacaciones",
            "CITT", "Certificado de incapacidad temporal",
            "DM", "Descanso médico",
            "LS", "Licencia sin goce de haber",
            "F", "Feriado gozado");

    private final UsuarioRepository usuarioRepository;
    private final AsignacionTurnoRepository asignacionRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final ObservacionTareoRepository observacionRepository;
    private final FeriadoService feriadoService;
    private final Clock reloj;

    public ReporteService(UsuarioRepository usuarioRepository, AsignacionTurnoRepository asignacionRepository,
                          AsistenciaRepository asistenciaRepository, ObservacionTareoRepository observacionRepository,
                          FeriadoService feriadoService, Clock reloj) {
        this.usuarioRepository = usuarioRepository;
        this.asignacionRepository = asignacionRepository;
        this.asistenciaRepository = asistenciaRepository;
        this.observacionRepository = observacionRepository;
        this.feriadoService = feriadoService;
        this.reloj = reloj;
    }

    // ------------------------------------------------------------------ Tareo mensual

    @Transactional(readOnly = true)
    public List<ReporteTareoDTO> tareoMensual(int year, int month, Long sedeId, Long areaId, Long usuarioId) {
        YearMonth mes = YearMonth.of(year, month);
        List<Usuario> usuarios = usuarioRepository.findAll().stream()
                .filter(u -> !Boolean.TRUE.equals(u.getEliminado()))
                // El administrador del sistema no marca asistencia: no es trabajador y no debe salir en el tareo
                .filter(u -> !esAdministrador(u))
                .filter(u -> usuarioId == null || u.getId().equals(usuarioId))
                .filter(u -> areaId == null || (u.getAreas() != null && u.getAreas().stream().anyMatch(a -> a.getId().equals(areaId))))
                .filter(u -> sedeId == null || (u.getAreas() != null && u.getAreas().stream()
                        .anyMatch(a -> a.getSede() != null && a.getSede().getId().equals(sedeId))))
                .toList();
        // Tres consultas para todo el mes (antes eran dos por cada trabajador)
        List<AsignacionTurno> asignaciones = asignacionRepository.findByFechaBetween(mes.atDay(1), mes.atEndOfMonth());
        List<Asistencia> asistencias = asistenciaRepository.findByFechaBetween(mes.atDay(1), mes.atEndOfMonth());
        Map<Long, String> observaciones = observacionRepository.findByAnioAndMes(year, month).stream()
                .collect(Collectors.toMap(o -> o.getUsuario().getId(), ObservacionTareo::getTexto, (a, b) -> a));
        return calcularTareo(mes, usuarios, asignaciones, asistencias, feriadoService.fechasDelMes(mes),
                observaciones, LocalDateTime.now(reloj));
    }

    static boolean esAdministrador(Usuario u) {
        return u.getRoles() != null && u.getRoles().stream().anyMatch(r -> "ROLE_ADMIN".equals(r.getNombre()));
    }

    /** Cálculo puro del tareo: mismo resultado para los mismos datos, sin base de datos. */
    public static List<ReporteTareoDTO> calcularTareo(YearMonth mes, List<Usuario> usuarios, List<AsignacionTurno> asignaciones,
                                                      List<Asistencia> asistencias, Set<LocalDate> feriados,
                                                      Map<Long, String> observaciones, LocalDateTime ahora) {
        Map<Long, List<AsignacionTurno>> asigPorUsuario = asignaciones.stream()
                .collect(Collectors.groupingBy(a -> a.getUsuario().getId()));
        Map<Long, List<Asistencia>> asistPorUsuario = asistencias.stream()
                .collect(Collectors.groupingBy(a -> a.getUsuario().getId()));

        List<ReporteTareoDTO> reporte = new ArrayList<>();
        for (Usuario u : usuarios) {
            List<AsignacionTurno> asigs = new ArrayList<>(asigPorUsuario.getOrDefault(u.getId(), List.of()));
            asigs.sort(Comparator.comparing(AsignacionTurno::getFecha).thenComparing(a -> a.getTurno().getHoraInicio()));
            Asistencias asist = new Asistencias(asistPorUsuario.getOrDefault(u.getId(), List.of()));
            ReporteTareoDTO dto = datosTrabajador(u);
            dto.setObservacion(observaciones.get(u.getId()));
            resumirHoras(dto, asigs, asist, feriados, ahora);
            llenarDias(dto, mes, asigs, asist, feriados, u.getFechaIngreso(), ahora);
            reporte.add(dto);
        }
        return reporte;
    }

    private static ReporteTareoDTO datosTrabajador(Usuario u) {
        ReporteTareoDTO dto = new ReporteTareoDTO();
        dto.setUsuarioId(u.getId());
        dto.setNombres(u.getNombres());
        dto.setApellidos(u.getApellidos());
        dto.setDni(u.getDni());
        dto.setFechaIngreso(u.getFechaIngreso());
        dto.setTipoContrato(u.getTipoContrato() != null ? u.getTipoContrato() : "PLANILLA");
        dto.setBanco(u.getBanco());
        dto.setNumeroCuenta(u.getNumeroCuenta());
        dto.setRegimenPensionario(u.getRegimenPensionario());
        return dto;
    }

    // Resumen por turno: asistencias, faltas, tardanzas, horas pactadas, reales y extras (RF20)
    private static void resumirHoras(ReporteTareoDTO dto, List<AsignacionTurno> asigs, Asistencias asist,
                                     Set<LocalDate> feriados, LocalDateTime ahora) {
        int faltas = 0, tardanzas = 0, asistidos = 0, justificados = 0;
        long minsTardanza = 0;
        double horasReales = 0, horasPactadas = 0, horasExtras = 0;

        for (AsignacionTurno asig : asigs) {
            Turno turno = asig.getTurno();
            long minutosTurno = turno.duracionMinutos();
            Asistencia a = asist.deTurno(asig);
            boolean conEntrada = a != null && a.getHoraEntrada() != null;

            // Turnos que aún no terminan y sin entrada: todavía no son falta ni horas pactadas vencidas
            if (!conEntrada && !ahora.isAfter(finTurno(asig))) {
                continue;
            }
            if (!conEntrada) {
                if (esJustificado(a)) {
                    justificados++;
                    horasPactadas += minutosTurno / 60.0;
                } else if (feriados.contains(asig.getFecha()) && !esFalta(a)) {
                    justificados++; // feriado gozado: no es falta ni horas pactadas
                } else {
                    faltas++;
                    horasPactadas += minutosTurno / 60.0;
                }
                continue;
            }

            horasPactadas += minutosTurno / 60.0;
            asistidos++;
            long tarde = esJustificado(a) ? 0 : minutosTarde(turno, a);
            if (tarde > 0) {
                tardanzas++;
                minsTardanza += tarde;
            }
            if (a.getHoraSalida() != null) {
                long trabajados = minutosTrabajados(a, minutosTurno);
                horasReales += trabajados / 60.0;
                if (trabajados > minutosTurno) {
                    horasExtras += (trabajados - minutosTurno) / 60.0;
                }
            }
        }

        // Ausencias registradas en días sin turno asignado (ej. vacaciones) también son justificadas
        Set<LocalDate> diasConTurno = asigs.stream().map(AsignacionTurno::getFecha).collect(Collectors.toSet());
        for (Asistencia a : asist.todas) {
            if (!diasConTurno.contains(a.getFecha()) && a.getHoraEntrada() == null && esJustificado(a)
                    && !a.getFecha().isAfter(ahora.toLocalDate())) {
                justificados++;
            }
        }

        dto.setDiasAsignados(asigs.size());
        dto.setDiasAsistidos(asistidos);
        dto.setJustificados(justificados);
        dto.setFaltas(faltas);
        dto.setTardanzas(tardanzas);
        dto.setTotalMinutosTardanza(minsTardanza);
        dto.setHorasEsperadas(redondear(horasPactadas));
        dto.setHorasTrabajadasReal(redondear(horasReales));
        dto.setHorasExtras(redondear(horasExtras));
    }

    /**
     * Código de tareo de cada día del mes (índice 0 = día 1):
     * 1 laboró, 2 descanso, 0 falta, V/CITT/DM/LS/F ausencia o feriado, J justificado (otro motivo),
     * "" día aún no vencido o anterior a su fecha de ingreso.
     */
    private static void llenarDias(ReporteTareoDTO dto, YearMonth mes, List<AsignacionTurno> asigs, Asistencias asist,
                                   Set<LocalDate> feriados, LocalDate fechaIngreso, LocalDateTime ahora) {
        Map<LocalDate, List<AsignacionTurno>> asigPorDia = asigs.stream()
                .collect(Collectors.groupingBy(AsignacionTurno::getFecha));
        List<String> dias = new ArrayList<>();
        int laborados = 0;
        for (int d = 1; d <= mes.lengthOfMonth(); d++) {
            LocalDate fecha = mes.atDay(d);
            String codigo = codigoDelDia(fecha, asigPorDia.getOrDefault(fecha, List.of()), asist.delDia(fecha),
                    feriados.contains(fecha), fechaIngreso, ahora);
            if ("1".equals(codigo)) laborados++;
            dias.add(codigo);
        }
        dto.setDias(dias);
        dto.setDiasLaborados(laborados);
    }

    static String codigoDelDia(LocalDate fecha, List<AsignacionTurno> turnosDelDia, List<Asistencia> registrosDelDia,
                               boolean feriado, LocalDate fechaIngreso, LocalDateTime ahora) {
        if (registrosDelDia.stream().anyMatch(a -> a.getHoraEntrada() != null)) {
            return "1"; // con al menos un turno trabajado, el día cuenta como laborado
        }
        Optional<Asistencia> justificada = registrosDelDia.stream().filter(ReporteService::esJustificado).findFirst();
        if (justificada.isPresent()) {
            return justificada.get().getTipoAusencia() != null ? justificada.get().getTipoAusencia() : "J";
        }
        if (fechaIngreso != null && fecha.isBefore(fechaIngreso)) {
            return "";
        }
        boolean faltaRegistrada = registrosDelDia.stream().anyMatch(ReporteService::esFalta);
        if (feriado && !faltaRegistrada) {
            return "F"; // feriado gozado
        }
        if (!turnosDelDia.isEmpty()) {
            boolean todosTerminaron = turnosDelDia.stream().allMatch(t -> ahora.isAfter(finTurno(t)));
            return todosTerminaron || faltaRegistrada ? "0" : "";
        }
        if (faltaRegistrada) {
            return "0";
        }
        // Hoy todavía puede marcar: solo los días ya pasados sin turno ni marcación son descanso
        return fecha.isBefore(ahora.toLocalDate()) ? "2" : "";
    }

    // ------------------------------------------------------------------ Reporte diario (RF20)

    @Transactional(readOnly = true)
    public List<ReporteDiarioDTO> reporteDiario(LocalDate fecha, Long sedeId, Long areaId) {
        LocalDateTime ahora = LocalDateTime.now(reloj);
        boolean feriado = feriadoService.esFeriado(fecha);
        Asistencias asist = new Asistencias(asistenciaRepository.findByFecha(fecha));
        List<ReporteDiarioDTO> reporte = new ArrayList<>();

        for (AsignacionTurno asig : asignacionRepository.findByFecha(fecha)) {
            Usuario u = asig.getUsuario();
            if (Boolean.TRUE.equals(u.getEliminado())) {
                continue;
            }
            Asistencia asistencia = asist.deTurno(asig);

            // Área y sede del turno: la registrada en la marcación, la de reemplazo o la primera área del trabajador
            Area area = asistencia != null && asistencia.getArea() != null ? asistencia.getArea() : asig.getAreaOverride();
            if (area == null && u.getAreas() != null && !u.getAreas().isEmpty()) {
                area = u.getAreas().iterator().next();
            }
            Sede sede = asistencia != null && asistencia.getSede() != null ? asistencia.getSede() : asig.getSedeOverride();
            if (sede == null && area != null) {
                sede = area.getSede();
            }
            if (sedeId != null && (sede == null || !sede.getId().equals(sedeId))) continue;
            if (areaId != null && (area == null || !area.getId().equals(areaId))) continue;

            Turno turno = asig.getTurno();
            ReporteDiarioDTO dto = new ReporteDiarioDTO();
            dto.setUsuarioId(u.getId());
            dto.setNombres(u.getNombres());
            dto.setApellidos(u.getApellidos());
            dto.setDni(u.getDni());
            dto.setSede(sede != null ? sede.getNombre() : "-");
            dto.setArea(area != null ? area.getNombre() : "Sin área");
            dto.setTurno(turno.getNombre());
            dto.setHoraInicioTurno(turno.getHoraInicio());
            dto.setHoraFinTurno(turno.getHoraFin());

            LocalDateTime inicio = LocalDateTime.of(fecha, turno.getHoraInicio());
            LocalDateTime fin = inicio.plusMinutes(turno.duracionMinutos());

            if (esJustificado(asistencia)) {
                dto.setEstado("JUSTIFICADO");
                String tipo = asistencia.getTipoAusencia() != null
                        ? NOMBRES_AUSENCIA.getOrDefault(asistencia.getTipoAusencia(), asistencia.getTipoAusencia()) + ": " : "";
                dto.setObservacion(tipo + texto(asistencia.getMotivoJustificacion()));
            } else if (asistencia == null || asistencia.getHoraEntrada() == null) {
                if (ahora.isBefore(inicio)) {
                    dto.setEstado(feriado ? "FERIADO" : "PROGRAMADO");
                } else if (ahora.isBefore(fin)) {
                    dto.setEstado("SIN_MARCAR");
                    dto.setObservacion("Turno en curso sin marcación de entrada");
                } else {
                    dto.setEstado(feriado && !esFalta(asistencia) ? "FERIADO" : "FALTA");
                }
            } else {
                dto.setHoraEntrada(asistencia.getHoraEntrada());
                dto.setHoraSalida(asistencia.getHoraSalida());
                long tarde = minutosTarde(turno, asistencia);
                dto.setMinutosTardanza(tarde);
                dto.setEstado(tarde > 0 ? "TARDANZA" : "PUNTUAL");
                if (asistencia.getHoraSalida() != null) {
                    dto.setHorasTrabajadas(redondear(minutosTrabajados(asistencia, turno.duracionMinutos()) / 60.0));
                } else {
                    dto.setObservacion(ahora.isAfter(fin) ? "Salida no marcada" : "En turno");
                }
                if (asistencia.getMotivoJustificacion() != null && dto.getObservacion() == null) {
                    dto.setObservacion(asistencia.getMotivoJustificacion());
                }
            }
            if (asistencia != null && asistencia.getObservacion() != null) {
                dto.setObservacion(dto.getObservacion() == null ? asistencia.getObservacion()
                        : dto.getObservacion() + " | " + asistencia.getObservacion());
            }
            reporte.add(dto);
        }

        reporte.sort(Comparator.comparing(ReporteDiarioDTO::getSede)
                .thenComparing(ReporteDiarioDTO::getArea)
                .thenComparing(ReporteDiarioDTO::getHoraInicioTurno)
                .thenComparing(d -> texto(d.getApellidos())));
        return reporte;
    }

    // ------------------------------------------------------------------ Utilidades

    /** Asistencias de un trabajador, indexadas por turno y por día. */
    static final class Asistencias {
        final List<Asistencia> todas;
        private final Map<Long, Asistencia> porTurno = new HashMap<>();
        private final Map<String, Asistencia> diaCompleto = new HashMap<>();
        private final Map<LocalDate, List<Asistencia>> porDia = new HashMap<>();

        Asistencias(List<Asistencia> lista) {
            this.todas = lista;
            for (Asistencia a : lista.stream().sorted(Comparator.comparing(Asistencia::getId,
                    Comparator.nullsLast(Comparator.naturalOrder()))).toList()) {
                if (a.getAsignacion() != null) {
                    porTurno.putIfAbsent(a.getAsignacion().getId(), a);
                } else {
                    diaCompleto.putIfAbsent(key(a), a);
                }
                porDia.computeIfAbsent(a.getFecha(), f -> new ArrayList<>()).add(a);
            }
        }

        private static String key(Asistencia a) {
            return a.getUsuario().getId() + ":" + a.getFecha();
        }

        // Asistencia ligada al turno o, si no hay, el registro de día completo (ausencia que cubre todo el día)
        Asistencia deTurno(AsignacionTurno asig) {
            Asistencia a = porTurno.get(asig.getId());
            if (a != null) return a;
            return diaCompleto.get(asig.getUsuario().getId() + ":" + asig.getFecha());
        }

        List<Asistencia> delDia(LocalDate fecha) {
            return porDia.getOrDefault(fecha, List.of());
        }
    }

    static boolean esJustificado(Asistencia a) {
        return a != null && "JUSTIFICADO".equalsIgnoreCase(a.getEstado());
    }

    static boolean esFalta(Asistencia a) {
        return a != null && a.getHoraEntrada() == null && "FALTA".equalsIgnoreCase(a.getEstado());
    }

    static LocalDateTime finTurno(AsignacionTurno asig) {
        return LocalDateTime.of(asig.getFecha(), asig.getTurno().getHoraInicio()).plusMinutes(asig.getTurno().duracionMinutos());
    }

    // Minutos de tardanza desde el inicio del turno. Dentro de la tolerancia de la sede cuenta como puntual (0);
    // pasada la tolerancia se cuentan todos los minutos. Turno nocturno: una entrada pasada la medianoche
    // (ej. 00:30 para turno de 19:00) es tardanza del día anterior.
    static long minutosTarde(Turno turno, Asistencia a) {
        long diff = ChronoUnit.MINUTES.between(turno.getHoraInicio(), a.getHoraEntrada());
        if (diff < -12 * 60) diff += 24 * 60;
        int tolerancia = a.getSede() != null ? a.getSede().toleranciaEfectiva() : 0;
        return diff > tolerancia ? diff : 0;
    }

    static long minutosTrabajados(Asistencia a, long minutosTurno) {
        long trabajados = ChronoUnit.MINUTES.between(a.getHoraEntrada(), a.getHoraSalida());
        if (trabajados < 0 || (trabajados == 0 && minutosTurno == 24 * 60)) trabajados += 24 * 60;
        return trabajados;
    }

    private static double redondear(double horas) {
        return Math.round(horas * 100.0) / 100.0;
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
