package com.asistencia.backend.controllers;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.payload.response.ReporteTareoDTO;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
        
        YearMonth anioMes = YearMonth.of(year, month);
        LocalDate start = anioMes.atDay(1);
        LocalDate end = anioMes.atEndOfMonth();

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
            
            int faltas = 0;
            int tardanzas = 0;
            long minsTardanza = 0;
            double horasTrabajadas = 0.0;
            double horasEsperadas = 0.0;
            double horasExtras = 0.0;
            
            int diasAsistidos = 0;
            dto.setDiasAsignados(asignaciones.size());

            for (AsignacionTurno asig : asignaciones) {
                Turno turno = asig.getTurno();
                // Horas esperadas por día
                long expectedMins = ChronoUnit.MINUTES.between(turno.getHoraInicio(), turno.getHoraFin());
                if (expectedMins < 0) expectedMins += 24 * 60; // cruce de medianoche
                horasEsperadas += (expectedMins / 60.0);
                
                // Buscar si asistió este día
                Optional<Asistencia> asistHoy = asistencias.stream()
                        .filter(a -> a.getFecha().equals(asig.getFecha()))
                        .findFirst();
                        
                if (asistHoy.isEmpty() || asistHoy.get().getHoraEntrada() == null) {
                    faltas++;
                } else {
                    Asistencia a = asistHoy.get();
                    // Solo cuenta como asistido si marcó entrada (las filas FALTA del scheduler no tienen entrada)
                    diasAsistidos++;
                    // Calcular tardanzas
                    long diff = ChronoUnit.MINUTES.between(turno.getHoraInicio(), a.getHoraEntrada());
                    // Turno nocturno: una entrada pasada la medianoche (ej. 00:30 para turno de 19:00) es tardanza del día anterior
                    if (diff < -12 * 60) diff += 24 * 60;
                    if (diff > 0) {
                        tardanzas++;
                        minsTardanza += diff;
                    }
                    
                    // Calcular horas trabajadas reales y horas extras (RF20)
                    if (a.getHoraSalida() != null) {
                        long workedMins = ChronoUnit.MINUTES.between(a.getHoraEntrada(), a.getHoraSalida());
                        if (workedMins < 0) workedMins += 24 * 60;
                        horasTrabajadas += (workedMins / 60.0);
                        if (workedMins > expectedMins) {
                            horasExtras += ((workedMins - expectedMins) / 60.0);
                        }
                    }
                }
            }
            
            dto.setDiasAsistidos(diasAsistidos);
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
        csvBuilder.append("DNI,Nombres,Apellidos,Dias Asignados,Dias Asistidos,Faltas,Tardanzas,Minutos Tardanza,Horas Esperadas,Horas Reales,Horas Extras\n");

        if (datos != null) {
            for (ReporteTareoDTO d : datos) {
                csvBuilder.append(String.format(java.util.Locale.US, "%s,%s,%s,%d,%d,%d,%d,%d,%.2f,%.2f,%.2f\n",
                    csvCampo(d.getDni()), csvCampo(d.getNombres()), csvCampo(d.getApellidos()),
                    d.getDiasAsignados(), d.getDiasAsistidos(), d.getFaltas(),
                    d.getTardanzas(), d.getTotalMinutosTardanza(),
                    d.getHorasEsperadas(), d.getHorasTrabajadasReal(), d.getHorasExtras()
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

    // Encierra el campo entre comillas si contiene separador, comillas o saltos de línea
    private String csvCampo(String valor) {
        if (valor == null) return "";
        if (valor.contains(",") || valor.contains("\"") || valor.contains("\n")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}
