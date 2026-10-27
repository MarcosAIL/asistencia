package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Incidencia;
import com.asistencia.backend.repository.IncidenciaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/incidencias")
public class IncidenciaController {

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Incidencia> getAllIncidencias() {
        return incidenciaRepository.findAllByOrderByFechaReporteDesc();
    }

    @GetMapping("/pendientes")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Incidencia> getPendientes() {
        return incidenciaRepository.findByResueltaFalseOrderByFechaReporteDesc();
    }

    @GetMapping("/resumen")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<Map<String, Object>> getResumen() {
        long totalPendientes = incidenciaRepository.countByResueltaFalse();
        List<Incidencia> ultimasPendientes = incidenciaRepository.findByResueltaFalseOrderByFechaReporteDesc();
        if (ultimasPendientes.size() > 5) {
            ultimasPendientes = ultimasPendientes.subList(0, 5);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("totalPendientes", totalPendientes);
        response.put("ultimas", ultimasPendientes);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/resolver")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> resolverIncidencia(@PathVariable Long id) {
        Optional<Incidencia> incOpt = incidenciaRepository.findById(id);
        if (incOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Incidencia inc = incOpt.get();
        inc.setResuelta(true);
        incidenciaRepository.save(inc);
        return ResponseEntity.ok(Map.of("message", "Incidencia marcada como resuelta."));
    }
}
