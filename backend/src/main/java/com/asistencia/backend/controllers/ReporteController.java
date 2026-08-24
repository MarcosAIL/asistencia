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

    // Calcular tareo de todos los usuarios para un mes específico (ej: 2026-08)
    @GetMapping("/tareo")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<ReporteTareoDTO>> getTareoMensual(@RequestParam int year, @RequestParam int month) {
        List<Usuario> usuarios = usuarioRepository.findAll();
        List<ReporteTareoDTO> reporte = new ArrayList<>();
        
        YearMonth anioMes = YearMonth.of(year, month);
        LocalDate start = anioMes.atDay(1);
        LocalDate end = anioMes.atEndOfMonth();

        for (Usuario u : usuarios) {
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
            
            dto.setDiasAsignados(asignaciones.size());
            dto.setDiasAsistidos(asistencias.size());
            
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
                    // Calcular tardanzas
                    if (a.getHoraEntrada().isAfter(turno.getHoraInicio())) {
                        tardanzas++;
                        long diff = ChronoUnit.MINUTES.between(turno.getHoraInicio(), a.getHoraEntrada());
                        minsTardanza += diff;
                    }
                    
                    // Calcular horas trabajadas reales
                    if (a.getHoraSalida() != null) {
                        long workedMins = ChronoUnit.MINUTES.between(a.getHoraEntrada(), a.getHoraSalida());
                        if (workedMins < 0) workedMins += 24 * 60;
                        horasTrabajadas += (workedMins / 60.0);
                    }
                }
            }
            
            dto.setFaltas(faltas);
            dto.setTardanzas(tardanzas);
            dto.setTotalMinutosTardanza(minsTardanza);
            dto.setHorasEsperadas(Math.round(horasEsperadas * 100.0) / 100.0);
            dto.setHorasTrabajadasReal(Math.round(horasTrabajadas * 100.0) / 100.0);
            
            reporte.add(dto);
        }
        
        return ResponseEntity.ok(reporte);
    }
    
    // RF21: Exportar a CSV (Excel compatible)
    @GetMapping("/exportar/csv")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarCsv(@RequestParam int year, @RequestParam int month) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month).getBody();
        
        StringBuilder csvBuilder = new StringBuilder();
        csvBuilder.append("DNI,Nombres,Apellidos,Dias Asignados,Dias Asistidos,Faltas,Tardanzas,Minutos Tardanza,Horas Esperadas,Horas Reales\n");
        
        if (datos != null) {
            for (ReporteTareoDTO d : datos) {
                csvBuilder.append(String.format("%s,%s,%s,%d,%d,%d,%d,%d,%.2f,%.2f\n",
                    d.getDni(), d.getNombres(), d.getApellidos(),
                    d.getDiasAsignados(), d.getDiasAsistidos(), d.getFaltas(),
                    d.getTardanzas(), d.getTotalMinutosTardanza(),
                    d.getHorasEsperadas(), d.getHorasTrabajadasReal()
                ));
            }
        }
        
        byte[] csvBytes = csvBuilder.toString().getBytes();
        
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv"));
        headers.setContentDispositionFormData("attachment", "tareo_" + year + "_" + month + ".csv");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        
        return ResponseEntity.ok().headers(headers).body(csvBytes);
    }
}
