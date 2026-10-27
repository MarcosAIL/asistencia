package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Area;
import com.asistencia.backend.models.Sede;
import com.asistencia.backend.payload.request.AreaRequest;
import com.asistencia.backend.repository.AreaRepository;
import com.asistencia.backend.repository.SedeRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/areas")
public class AreaController {

    @Autowired
    private AreaRepository areaRepository;

    @Autowired
    private SedeRepository sedeRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Area> getAllAreas(@RequestParam(required = false) Long sedeId) {
        if (sedeId != null) {
            return areaRepository.findBySedeId(sedeId);
        }
        return areaRepository.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> getAreaById(@PathVariable Long id) {
        Optional<Area> areaOpt = areaRepository.findById(id);
        if (areaOpt.isPresent()) {
            return ResponseEntity.ok(areaOpt.get());
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createArea(@Valid @RequestBody AreaRequest request) {
        Optional<Sede> sedeOpt = sedeRepository.findById(request.getSedeId());
        if (sedeOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Error: Sede hospitalaria no encontrada con ID: " + request.getSedeId());
        }

        Area area = new Area();
        area.setNombre(request.getNombre());
        area.setSede(sedeOpt.get());

        areaRepository.save(area);
        return ResponseEntity.ok("Área registrada exitosamente!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateArea(@PathVariable Long id, @Valid @RequestBody AreaRequest request) {
        Optional<Area> areaOpt = areaRepository.findById(id);
        if (areaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<Sede> sedeOpt = sedeRepository.findById(request.getSedeId());
        if (sedeOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Error: Sede hospitalaria no encontrada con ID: " + request.getSedeId());
        }

        Area area = areaOpt.get();
        area.setNombre(request.getNombre());
        area.setSede(sedeOpt.get());

        areaRepository.save(area);
        return ResponseEntity.ok("Área actualizada exitosamente!");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteArea(@PathVariable Long id) {
        if (!areaRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        areaRepository.deleteById(id);
        return ResponseEntity.ok("Área eliminada exitosamente!");
    }
}
