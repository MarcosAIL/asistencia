package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Feriado;
import com.asistencia.backend.repository.FeriadoRepository;
import com.asistencia.backend.services.FeriadoService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/feriados")
@PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
public class FeriadoController {

    private final FeriadoService feriadoService;
    private final FeriadoRepository feriadoRepository;

    public FeriadoController(FeriadoService feriadoService, FeriadoRepository feriadoRepository) {
        this.feriadoService = feriadoService;
        this.feriadoRepository = feriadoRepository;
    }

    @GetMapping
    public List<Feriado> listar(@RequestParam int anio) {
        return feriadoService.delAnio(anio);
    }

    @PostMapping
    public ResponseEntity<?> crear(@RequestBody Map<String, String> body) {
        LocalDate fecha;
        try {
            fecha = LocalDate.parse(body.getOrDefault("fecha", ""));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body("Fecha no válida.");
        }
        String descripcion = body.getOrDefault("descripcion", "").trim();
        if (descripcion.isEmpty()) {
            return ResponseEntity.badRequest().body("La descripción es obligatoria.");
        }
        if (descripcion.length() > 120) descripcion = descripcion.substring(0, 120);
        if (feriadoRepository.existsByFecha(fecha)) {
            return ResponseEntity.badRequest().body("Ya existe un feriado el " + fecha + ".");
        }
        return ResponseEntity.ok(feriadoRepository.save(new Feriado(fecha, descripcion)));
    }

    // Carga los feriados nacionales del Perú del año (no duplica los que ya existen)
    @PostMapping("/nacionales")
    public ResponseEntity<String> cargarNacionales(@RequestParam int anio) {
        int creados = feriadoService.cargarNacionalesPeru(anio);
        return ResponseEntity.ok(creados == 0 ? "Los feriados nacionales de " + anio + " ya estaban cargados."
                : "Se agregaron " + creados + " feriados nacionales de " + anio + ".");
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        if (!feriadoRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        feriadoRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
