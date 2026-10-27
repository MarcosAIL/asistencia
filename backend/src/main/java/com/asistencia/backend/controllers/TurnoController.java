package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Turno;
import com.asistencia.backend.repository.TurnoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/turnos")
public class TurnoController {

    @Autowired
    private TurnoRepository turnoRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Turno> getAllTurnos() {
        return turnoRepository.findAll();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> createTurno(@RequestBody Turno turno) {
        if (turno.getHoraInicio() == null || turno.getHoraFin() == null) {
            return ResponseEntity.badRequest().body("La hora de inicio y la hora de fin del turno son obligatorias.");
        }
        turnoRepository.save(turno);
        return ResponseEntity.ok("Turno registrado exitosamente!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> updateTurno(@PathVariable Long id, @RequestBody Turno updatedTurno) {
        if (updatedTurno.getHoraInicio() == null || updatedTurno.getHoraFin() == null) {
            return ResponseEntity.badRequest().body("La hora de inicio y la hora de fin del turno son obligatorias.");
        }
        Optional<Turno> turnoOpt = turnoRepository.findById(id);
        if (turnoOpt.isPresent()) {
            Turno turno = turnoOpt.get();
            turno.setNombre(updatedTurno.getNombre());
            turno.setHoraInicio(updatedTurno.getHoraInicio());
            turno.setHoraFin(updatedTurno.getHoraFin());
            turno.setEsNocturno(updatedTurno.getEsNocturno());
            turnoRepository.save(turno);
            return ResponseEntity.ok("Turno actualizado exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> deleteTurno(@PathVariable Long id) {
        if (turnoRepository.existsById(id)) {
            turnoRepository.deleteById(id);
            return ResponseEntity.ok("Turno eliminado exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }
}
