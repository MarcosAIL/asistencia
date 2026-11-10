package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.response.ReporteDiarioDTO;
import com.asistencia.backend.payload.response.ReporteTareoDTO;
import com.asistencia.backend.reportes.ExportadorReportes;
import com.asistencia.backend.repository.AreaRepository;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.SedeRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/reportes")
public class ReporteController {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AsignacionTurnoRepository asignacionTurnoRepository;

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @Autowired
    private SedeRepository sedeRepository;

    @Autowired
    private AreaRepository areaRepository;

    @Autowired
    private com.asistencia.backend.repository.ObservacionTareoRepository observacionTareoRepository;

    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio",
            "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    // Calcular tareo de todos los usuarios para un mes específico con filtros opcionales (RF20, RF21)
    @GetMapping("/tareo")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<ReporteTareoDTO>> getTareoMensual(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<Usuario> usuarios = usuarioRepository.findAll();
        List<ReporteTareoDTO> reporte = new ArrayList<>();
        LocalDateTime ahora = LocalDateTime.now();
        
        YearMonth anioMes = YearMonth.of(year, month);
        LocalDate start = anioMes.atDay(1);
        LocalDate end = anioMes.atEndOfMonth();
        java.util.Map<Long, ObservacionTareo> observaciones = new java.util.HashMap<>();
        for (ObservacionTareo o : observacionTareoRepository.findByAnioAndMes(year, month)) {
            observaciones.put(o.getUsuario().getId(), o);
        }

        for (Usuario u : usuarios) {
            if (Boolean.TRUE.equals(u.getEliminado())) {
                continue;
            }
            if (usuarioId != null && !u.getId().equals(usuarioId)) {
                continue;
            }
            if (areaId != null) {
                boolean matchesArea = u.getAreas() != null && u.getAreas().stream().anyMatch(a -> a.getId().equals(areaId));
                if (!matchesArea) {
                    continue;
                }
            }
            if (sedeId != null) {
                boolean matchesSede = u.getAreas() != null && u.getAreas().stream().anyMatch(a -> a.getSede() != null && a.getSede().getId().equals(sedeId));
                if (!matchesSede) {
                    continue;
                }
            }

            List<AsignacionTurno> asignaciones = asignacionTurnoRepository.findByUsuarioAndFechaBetween(u, start, end);
            List<Asistencia> asistencias = asistenciaRepository.findByUsuarioAndFechaBetween(u, start, end);
            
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
            ObservacionTareo obs = observaciones.get(u.getId());
            dto.setObservacion(obs != null ? obs.getTexto() : null);

            int faltas = 0;
            int tardanzas = 0;
            long minsTardanza = 0;
            double horasTrabajadas = 0.0;
            double horasEsperadas = 0.0;
            double horasExtras = 0.0;
            
            int diasAsistidos = 0;
            int justificados = 0;
            dto.setDiasAsignados(asignaciones.size());

            for (AsignacionTurno asig : asignaciones) {
                Turno turno = asig.getTurno();
                long expectedMins = turno.duracionMinutos();

                // Buscar si asistió este día
                Optional<Asistencia> asistHoy = asistencias.stream()
                        .filter(a -> a.getFecha().equals(asig.getFecha()))
                        .findFirst();
                boolean conEntrada = asistHoy.isPresent() && asistHoy.get().getHoraEntrada() != null;

                // Turnos que aún no terminan y sin entrada: todavía no son falta ni horas pactadas vencidas
                LocalDateTime finTurno = LocalDateTime.of(asig.getFecha(), turno.getHoraFin());
                if (turno.cruzaMedianoche()) finTurno = finTurno.plusDays(1);
                if (!conEntrada && !ahora.isAfter(finTurno)) {
                    continue;
                }

                horasEsperadas += (expectedMins / 60.0);

                if (!conEntrada && "JUSTIFICADO".equalsIgnoreCase(asistHoy.map(Asistencia::getEstado).orElse(null))) {
                    justificados++;
                } else if (!conEntrada) {
                    faltas++;
                } else {
                    Asistencia a = asistHoy.get();
                    // Solo cuenta como asistido si marcó entrada (las filas FALTA del scheduler no tienen entrada)
                    diasAsistidos++;
                    // Calcular tardanzas
                    long diff = ChronoUnit.MINUTES.between(turno.getHoraInicio(), a.getHoraEntrada());
                    if ("JUSTIFICADO".equalsIgnoreCase(a.getEstado())) diff = 0; // tardanza justificada por el supervisor
                    // Turno nocturno: una entrada pasada la medianoche (ej. 00:30 para turno de 19:00) es tardanza del día anterior
                    if (diff < -12 * 60) diff += 24 * 60;
                    if (diff > 0) {
                        tardanzas++;
                        minsTardanza += diff;
                    }
                    
                    // Calcular horas trabajadas reales y horas extras (RF20)
                    if (a.getHoraSalida() != null) {
                        long workedMins = ChronoUnit.MINUTES.between(a.getHoraEntrada(), a.getHoraSalida());
                        if (workedMins < 0 || (workedMins == 0 && expectedMins == 24 * 60)) workedMins += 24 * 60;
                        horasTrabajadas += (workedMins / 60.0);
                        if (workedMins > expectedMins) {
                            horasExtras += ((workedMins - expectedMins) / 60.0);
                        }
                    }
                }
            }
            
            // Ausencias registradas en días sin turno asignado (ej. vacaciones) también son justificadas
            for (Asistencia a : asistencias) {
                boolean tieneTurno = asignaciones.stream().anyMatch(x -> x.getFecha().equals(a.getFecha()));
                if (!tieneTurno && a.getHoraEntrada() == null && "JUSTIFICADO".equalsIgnoreCase(a.getEstado())
                        && !a.getFecha().isAfter(ahora.toLocalDate())) {
                    justificados++;
                }
            }

            llenarDias(dto, anioMes, asignaciones, asistencias, u.getFechaIngreso(), ahora);

            dto.setDiasAsistidos(diasAsistidos);
            dto.setJustificados(justificados);
            dto.setFaltas(faltas);
            dto.setTardanzas(tardanzas);
            dto.setTotalMinutosTardanza(minsTardanza);
            dto.setHorasEsperadas(Math.round(horasEsperadas * 100.0) / 100.0);
            dto.setHorasTrabajadasReal(Math.round(horasTrabajadas * 100.0) / 100.0);
            dto.setHorasExtras(Math.round(horasExtras * 100.0) / 100.0);
            
            reporte.add(dto);
        }
        
        return ResponseEntity.ok(reporte);
    }
    
    // RF21: Exportar a CSV (Excel compatible) con filtros y horas extras
    @GetMapping("/exportar/csv")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarCsv(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        
        // BOM UTF-8 para que Excel muestre bien las tildes y la ñ
        StringBuilder csvBuilder = new StringBuilder("\uFEFF");
        csvBuilder.append("DNI,Nombres,Apellidos,Dias Asignados,Dias Asistidos,Justificados,Faltas,Tardanzas,Minutos Tardanza,Horas Esperadas,Horas Reales,Horas Extras,Observaciones\n");

        if (datos != null) {
            for (ReporteTareoDTO d : datos) {
                csvBuilder.append(String.format(java.util.Locale.US, "%s,%s,%s,%d,%d,%d,%d,%d,%d,%.2f,%.2f,%.2f,%s\n",
                    csvCampo(d.getDni()), csvCampo(d.getNombres()), csvCampo(d.getApellidos()),
                    d.getDiasAsignados(), d.getDiasAsistidos(), d.getJustificados(), d.getFaltas(),
                    d.getTardanzas(), d.getTotalMinutosTardanza(),
                    d.getHorasEsperadas(), d.getHorasTrabajadasReal(), d.getHorasExtras(),
                    csvCampo(d.getObservacion())
                ));
            }
        }
        
        byte[] csvBytes = csvBuilder.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv; charset=UTF-8"));
        headers.setContentDispositionFormData("attachment", "tareo_" + year + "_" + month + ".csv");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        
        return ResponseEntity.ok().headers(headers).body(csvBytes);
    }

    // RF21: Tareo mensual en Excel (.xlsx) con valores numéricos reales
    @GetMapping("/exportar/excel")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarTareoExcel(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        byte[] archivo = ExportadorReportes.excel(tituloTareo(year, month), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_TAREO, filasTareo(datos));
        return descarga(archivo, XLSX, "tareo_" + year + "_" + month + ".xlsx");
    }

    // RF21: Tareo mensual en PDF
    @GetMapping("/exportar/pdf")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarTareoPdf(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        byte[] archivo = ExportadorReportes.pdf(tituloTareo(year, month), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_TAREO, filasTareo(datos));
        return descarga(archivo, MediaType.APPLICATION_PDF, "tareo_" + year + "_" + month + ".pdf");
    }

    // RF20: Reporte diario de asistencia (un registro por turno asignado en la fecha)
    @GetMapping("/diario")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<ReporteDiarioDTO>> getReporteDiario(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId) {
        LocalDateTime ahora = LocalDateTime.now();
        List<ReporteDiarioDTO> reporte = new ArrayList<>();

        for (AsignacionTurno asig : asignacionTurnoRepository.findByFecha(fecha)) {
            Usuario u = asig.getUsuario();
            if (Boolean.TRUE.equals(u.getEliminado())) {
                continue;
            }
            Asistencia asistencia = asistenciaRepository.findByUsuarioAndFecha(u, fecha).orElse(null);

            // Área y sede del turno: la registrada en la marcación, la de reemplazo o la primera área del trabajador
            Area area = asistencia != null && asistencia.getArea() != null ? asistencia.getArea() : asig.getAreaOverride();
            if (area == null && u.getAreas() != null && !u.getAreas().isEmpty()) {
                area = u.getAreas().iterator().next();
            }
            Sede sede = asistencia != null && asistencia.getSede() != null ? asistencia.getSede() : asig.getSedeOverride();
            if (sede == null && area != null) {
                sede = area.getSede();
            }
            if (sedeId != null && (sede == null || !sede.getId().equals(sedeId))) {
                continue;
            }
            if (areaId != null && (area == null || !area.getId().equals(areaId))) {
                continue;
            }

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

            if (asistencia != null && "JUSTIFICADO".equalsIgnoreCase(asistencia.getEstado())) {
                dto.setEstado("JUSTIFICADO");
                String tipo = asistencia.getTipoAusencia() != null ? NOMBRES_AUSENCIA.getOrDefault(asistencia.getTipoAusencia(), asistencia.getTipoAusencia()) + ": " : "";
                dto.setObservacion(tipo + valor(asistencia.getMotivoJustificacion()));
            } else if (asistencia == null || asistencia.getHoraEntrada() == null) {
                if (ahora.isBefore(inicio)) {
                    dto.setEstado("PROGRAMADO");
                } else if (ahora.isBefore(fin)) {
                    dto.setEstado("SIN_MARCAR");
                    dto.setObservacion("Turno en curso sin marcación de entrada");
                } else {
                    dto.setEstado("FALTA");
                }
            } else {
                dto.setHoraEntrada(asistencia.getHoraEntrada());
                dto.setHoraSalida(asistencia.getHoraSalida());
                long diff = ChronoUnit.MINUTES.between(turno.getHoraInicio(), asistencia.getHoraEntrada());
                if (diff < -12 * 60) diff += 24 * 60;
                dto.setMinutosTardanza(Math.max(diff, 0));
                dto.setEstado(diff > 0 ? "TARDANZA" : "PUNTUAL");
                if (asistencia.getHoraSalida() != null) {
                    long trabajados = ChronoUnit.MINUTES.between(asistencia.getHoraEntrada(), asistencia.getHoraSalida());
                    if (trabajados < 0 || (trabajados == 0 && turno.duracionMinutos() == 24 * 60)) trabajados += 24 * 60;
                    dto.setHorasTrabajadas(Math.round(trabajados / 60.0 * 100.0) / 100.0);
                } else if (ahora.isAfter(fin)) {
                    dto.setObservacion("Salida no marcada");
                } else {
                    dto.setObservacion("En turno");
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
                .thenComparing(d -> d.getApellidos() == null ? "" : d.getApellidos()));
        return ResponseEntity.ok(reporte);
    }

    @GetMapping("/diario/exportar/excel")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarDiarioExcel(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId) {
        byte[] archivo = ExportadorReportes.excel(tituloDiario(fecha), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_DIARIO, filasDiario(getReporteDiario(fecha, sedeId, areaId).getBody()));
        return descarga(archivo, XLSX, "reporte_diario_" + fecha + ".xlsx");
    }

    @GetMapping("/diario/exportar/pdf")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarDiarioPdf(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId) {
        byte[] archivo = ExportadorReportes.pdf(tituloDiario(fecha), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_DIARIO, filasDiario(getReporteDiario(fecha, sedeId, areaId).getBody()));
        return descarga(archivo, MediaType.APPLICATION_PDF, "reporte_diario_" + fecha + ".pdf");
    }

    // Formato tareo de RR. HH.: grilla por día del mes, una hoja para PLANILLA y otra para RH
    @GetMapping("/exportar/formato-tareo")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarFormatoTareo(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        if (datos == null) datos = new ArrayList<>();
        Comparator<ReporteTareoDTO> orden = Comparator.comparing(d -> valor(d.getApellidos()).toUpperCase());
        List<ReporteTareoDTO> planilla = datos.stream().filter(d -> !"RH".equalsIgnoreCase(d.getTipoContrato())).sorted(orden).toList();
        List<ReporteTareoDTO> rh = datos.stream().filter(d -> "RH".equalsIgnoreCase(d.getTipoContrato())).sorted(orden).toList();
        String periodo = "MES DE " + MESES[month - 1].toUpperCase() + " DEL " + year;
        String lugar = descripcionFiltros(sedeId, areaId).toUpperCase();
        byte[] archivo = ExportadorReportes.excelFormatoTareo(YearMonth.of(year, month), periodo, lugar, planilla, rh);
        return descarga(archivo, XLSX, "formato_tareo_" + year + "_" + month + ".xlsx");
    }

    // Guarda (o borra si viene vacía) la observación mensual de RR. HH. de un trabajador
    @PutMapping("/tareo/observacion")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> guardarObservacionTareo(@RequestBody java.util.Map<String, Object> body) {
        Object uid = body.get("usuarioId");
        Object anio = body.get("year");
        Object mes = body.get("month");
        if (uid == null || anio == null || mes == null) {
            return ResponseEntity.badRequest().body("usuarioId, year y month son obligatorios.");
        }
        Usuario usuario = usuarioRepository.findById(Long.valueOf(uid.toString())).orElse(null);
        if (usuario == null) {
            return ResponseEntity.badRequest().body("Trabajador no encontrado.");
        }
        int y = Integer.parseInt(anio.toString());
        int m = Integer.parseInt(mes.toString());
        if (m < 1 || m > 12) {
            return ResponseEntity.badRequest().body("Mes no válido.");
        }
        String texto = body.get("observacion") == null ? "" : body.get("observacion").toString().trim();
        if (texto.length() > 500) texto = texto.substring(0, 500);

        Optional<ObservacionTareo> existente = observacionTareoRepository.findByUsuarioAndAnioAndMes(usuario, y, m);
        if (texto.isEmpty()) {
            existente.ifPresent(observacionTareoRepository::delete);
            return ResponseEntity.ok("Observación eliminada.");
        }
        ObservacionTareo obs = existente.orElseGet(ObservacionTareo::new);
        obs.setUsuario(usuario);
        obs.setAnio(y);
        obs.setMes(m);
        obs.setTexto(texto);
        observacionTareoRepository.save(obs);
        return ResponseEntity.ok("Observación guardada.");
    }

    private static final java.util.Map<String, String> NOMBRES_AUSENCIA = java.util.Map.of(
            "V", "Vacaciones",
            "CITT", "Certificado de incapacidad temporal",
            "DM", "Descanso médico",
            "LS", "Licencia sin goce de haber",
            "F", "Feriado gozado");

    // Calcula el código de tareo de cada día del mes para un trabajador
    private void llenarDias(ReporteTareoDTO dto, YearMonth anioMes, List<AsignacionTurno> asignaciones,
                            List<Asistencia> asistencias, LocalDate fechaIngreso, LocalDateTime ahora) {
        java.util.Map<LocalDate, AsignacionTurno> porFechaAsig = new java.util.HashMap<>();
        for (AsignacionTurno a : asignaciones) porFechaAsig.put(a.getFecha(), a);
        java.util.Map<LocalDate, Asistencia> porFechaAsist = new java.util.HashMap<>();
        for (Asistencia a : asistencias) porFechaAsist.put(a.getFecha(), a);

        List<String> dias = new ArrayList<>();
        int laborados = 0;
        for (int d = 1; d <= anioMes.lengthOfMonth(); d++) {
            LocalDate fecha = anioMes.atDay(d);
            Asistencia asist = porFechaAsist.get(fecha);
            AsignacionTurno asig = porFechaAsig.get(fecha);
            String codigo;
            if (asist != null && asist.getHoraEntrada() != null) {
                codigo = "1";
            } else if (asist != null && "JUSTIFICADO".equalsIgnoreCase(asist.getEstado())) {
                codigo = asist.getTipoAusencia() != null ? asist.getTipoAusencia() : "J";
            } else if (fechaIngreso != null && fecha.isBefore(fechaIngreso)) {
                codigo = "";
            } else if (asig != null) {
                LocalDateTime fin = LocalDateTime.of(fecha, asig.getTurno().getHoraInicio())
                        .plusMinutes(asig.getTurno().duracionMinutos());
                codigo = ahora.isAfter(fin) ? "0" : "";
            } else if (asist != null && "FALTA".equalsIgnoreCase(asist.getEstado())) {
                codigo = "0";
            } else {
                // Hoy todavía puede marcar: solo los días ya pasados sin turno ni marcación son descanso
                codigo = fecha.isBefore(ahora.toLocalDate()) ? "2" : "";
            }
            if ("1".equals(codigo)) laborados++;
            dias.add(codigo);
        }
        dto.setDias(dias);
        dto.setDiasLaborados(laborados);
    }

    private static final List<String> ENCABEZADOS_TAREO = List.of("DNI", "Nombres", "Apellidos", "Días Asig.",
            "Días Asist.", "Justif.", "Faltas", "Tardanzas", "Min. Tardanza", "Hrs Pactadas", "Hrs Reales", "Hrs Extras",
            "Observaciones");

    private static final List<String> ENCABEZADOS_DIARIO = List.of("DNI", "Trabajador", "Sede", "Área", "Turno",
            "Horario", "Entrada", "Salida", "Estado", "Min. Tard.", "Hrs Trab.", "Observación");

    private List<List<Object>> filasTareo(List<ReporteTareoDTO> datos) {
        List<List<Object>> filas = new ArrayList<>();
        if (datos == null) return filas;
        for (ReporteTareoDTO d : datos) {
            filas.add(List.of(valor(d.getDni()), valor(d.getNombres()), valor(d.getApellidos()),
                    d.getDiasAsignados(), d.getDiasAsistidos(), d.getJustificados(), d.getFaltas(), d.getTardanzas(),
                    d.getTotalMinutosTardanza(), d.getHorasEsperadas(), d.getHorasTrabajadasReal(), d.getHorasExtras(),
                    valor(d.getObservacion())));
        }
        return filas;
    }

    private List<List<Object>> filasDiario(List<ReporteDiarioDTO> datos) {
        List<List<Object>> filas = new ArrayList<>();
        if (datos == null) return filas;
        for (ReporteDiarioDTO d : datos) {
            filas.add(List.of(valor(d.getDni()), valor(d.getApellidos()) + ", " + valor(d.getNombres()),
                    d.getSede(), d.getArea(), valor(d.getTurno()),
                    d.getHoraInicioTurno() + " - " + d.getHoraFinTurno(),
                    d.getHoraEntrada() != null ? d.getHoraEntrada().withNano(0).toString() : "-",
                    d.getHoraSalida() != null ? d.getHoraSalida().withNano(0).toString() : "-",
                    d.getEstado(), d.getMinutosTardanza(), d.getHorasTrabajadas(), valor(d.getObservacion())));
        }
        return filas;
    }

    private String valor(String s) {
        return s == null ? "" : s;
    }

    private String tituloTareo(int year, int month) {
        return "Reporte Mensual de Tareo - " + MESES[month - 1] + " " + year;
    }

    private String tituloDiario(LocalDate fecha) {
        return "Reporte Diario de Asistencia - " + fecha.format(FORMATO_FECHA);
    }

    private String descripcionFiltros(Long sedeId, Long areaId) {
        String sede = sedeId == null ? "Todas" : sedeRepository.findById(sedeId).map(Sede::getNombre).orElse("ID " + sedeId);
        String area = areaId == null ? "Todas" : areaRepository.findById(areaId).map(Area::getNombre).orElse("ID " + areaId);
        return "Sede: " + sede + "   |   Área: " + area;
    }

    private ResponseEntity<byte[]> descarga(byte[] archivo, MediaType tipo, String nombre) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(tipo);
        headers.setContentDispositionFormData("attachment", nombre);
        return ResponseEntity.ok().headers(headers).body(archivo);
    }

    // Encierra el campo entre comillas si contiene separador, comillas o saltos de línea
    private String csvCampo(String valor) {
        if (valor == null) return "";
        if (valor.contains(",") || valor.contains("\"") || valor.contains("\n")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}
