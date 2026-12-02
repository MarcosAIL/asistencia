package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Sede;
import com.asistencia.backend.repository.SedeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sedes")
public class SedeController {

    @Autowired
    SedeRepository sedeRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Sede> getAllSedes() {
        return sedeRepository.findAll();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createSede(@RequestBody Sede sede) {
        sedeRepository.save(sede);
        return ResponseEntity.ok("Sede registrada exitosamente!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateSede(@PathVariable Long id, @RequestBody Sede updatedSede) {
        java.util.Optional<Sede> sedeOpt = sedeRepository.findById(id);
        if (sedeOpt.isPresent()) {
            Sede sede = sedeOpt.get();
            sede.setNombre(updatedSede.getNombre());
            sede.setCiudad(updatedSede.getCiudad());
            sede.setProvincia(updatedSede.getProvincia());
            sede.setDireccion(updatedSede.getDireccion());
            sede.setLatitud(updatedSede.getLatitud());
            sede.setLongitud(updatedSede.getLongitud());
            sede.setRadioPermitido(updatedSede.getRadioPermitido());
            sede.setToleranciaMinutos(updatedSede.getToleranciaMinutos());
            sedeRepository.save(sede);
            return ResponseEntity.ok("Sede actualizada exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }

    // Tolerancia de tardanza de la sede: la decide el supervisor de cada sede (o el administrador)
    @PutMapping("/{id}/tolerancia")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> cambiarTolerancia(@PathVariable Long id, @RequestBody java.util.Map<String, Integer> cuerpo) {
        Integer minutos = cuerpo.get("minutos");
        if (minutos == null || minutos < 0 || minutos > 60) {
            return ResponseEntity.badRequest().body("La tolerancia debe estar entre 0 y 60 minutos.");
        }
        return sedeRepository.findById(id).<ResponseEntity<?>>map(sede -> {
            sede.setToleranciaMinutos(minutos);
            sedeRepository.save(sede);
            return ResponseEntity.ok("Tolerancia de " + sede.getNombre() + ": " + minutos + " minuto(s).");
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteSede(@PathVariable Long id) {
        if (sedeRepository.existsById(id)) {
            sedeRepository.deleteById(id);
            return ResponseEntity.ok("Sede eliminada exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }
}
