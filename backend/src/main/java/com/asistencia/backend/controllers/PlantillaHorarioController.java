package com.asistencia.backend.controllers;

import com.asistencia.backend.models.PlantillaHorario;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.payload.request.PlantillaHorarioRequest;
import com.asistencia.backend.repository.PlantillaHorarioRepository;
import com.asistencia.backend.repository.TurnoRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/plantillas-horarios")
public class PlantillaHorarioController {

    @Autowired
    private PlantillaHorarioRepository plantillaRepository;

    @Autowired
    private TurnoRepository turnoRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<PlantillaHorario> getAllPlantillas() {
        return plantillaRepository.findByActivaTrue();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> getPlantillaById(@PathVariable Long id) {
        Optional<PlantillaHorario> plantillaOpt = plantillaRepository.findById(id);
        if (plantillaOpt.isPresent()) {
            return ResponseEntity.ok(plantillaOpt.get());
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> createPlantilla(@Valid @RequestBody PlantillaHorarioRequest request) {
        Optional<Turno> turnoOpt = turnoRepository.findById(request.getTurnoId());
        if (turnoOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Error: Turno no encontrado con ID: " + request.getTurnoId());
        }

        PlantillaHorario plantilla = new PlantillaHorario();
        plantilla.setNombre(request.getNombre());
        plantilla.setDescripcion(request.getDescripcion());
        plantilla.setTurno(turnoOpt.get());
        plantilla.setDiasLaborables(request.getDiasLaborables() != null ? request.getDiasLaborables() : "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES,SABADO");
        plantilla.setDiaDescanso(request.getDiaDescanso() != null ? request.getDiaDescanso() : "DOMINGO");
        plantilla.setActiva(true);

        plantillaRepository.save(plantilla);
        return ResponseEntity.ok("Plantilla de horario registrada exitosamente!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> updatePlantilla(@PathVariable Long id, @Valid @RequestBody PlantillaHorarioRequest request) {
        Optional<PlantillaHorario> plantillaOpt = plantillaRepository.findById(id);
        if (plantillaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<Turno> turnoOpt = turnoRepository.findById(request.getTurnoId());
        if (turnoOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Error: Turno no encontrado con ID: " + request.getTurnoId());
        }

        PlantillaHorario plantilla = plantillaOpt.get();
        plantilla.setNombre(request.getNombre());
        plantilla.setDescripcion(request.getDescripcion());
        plantilla.setTurno(turnoOpt.get());
        plantilla.setDiasLaborables(request.getDiasLaborables());
        plantilla.setDiaDescanso(request.getDiaDescanso());

        plantillaRepository.save(plantilla);
        return ResponseEntity.ok("Plantilla de horario actualizada exitosamente!");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> deletePlantilla(@PathVariable Long id) {
        Optional<PlantillaHorario> plantillaOpt = plantillaRepository.findById(id);
        if (plantillaOpt.isPresent()) {
            PlantillaHorario plantilla = plantillaOpt.get();
            plantilla.setActiva(false); // Borrado lógico
            plantillaRepository.save(plantilla);
            return ResponseEntity.ok("Plantilla de horario desactivada exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }
}
