package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.AsignacionTurnoRequest;
import com.asistencia.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/asignaciones")
public class AsignacionTurnoController {

    @Autowired
    private AsignacionTurnoRepository asignacionRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private TurnoRepository turnoRepository;

    @Autowired
    private SedeRepository sedeRepository;

    @Autowired
    private AreaRepository areaRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<AsignacionTurno> getAllAsignaciones() {
        return asignacionRepository.findAll();
    }

    @GetMapping("/usuario/{usuarioId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR') or hasRole('USER')")
    public List<AsignacionTurno> getAsignacionesByUsuario(@PathVariable Long usuarioId) {
        Usuario usuario = usuarioRepository.findById(usuarioId).orElse(null);
        if(usuario == null) return List.of();
        return asignacionRepository.findByUsuario(usuario);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> createAsignacion(@RequestBody AsignacionTurnoRequest req) {
        Optional<Usuario> usuarioOpt = usuarioRepository.findById(req.getUsuarioId());
        Optional<Turno> turnoOpt = turnoRepository.findById(req.getTurnoId());
        
        if (usuarioOpt.isEmpty() || turnoOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Usuario o Turno no válidos");
        }

        AsignacionTurno asignacion = new AsignacionTurno();
        asignacion.setUsuario(usuarioOpt.get());
        asignacion.setTurno(turnoOpt.get());
        asignacion.setFecha(req.getFecha());

        if (req.getSedeOverrideId() != null) {
            sedeRepository.findById(req.getSedeOverrideId()).ifPresent(asignacion::setSedeOverride);
        }
        if (req.getAreaOverrideId() != null) {
            areaRepository.findById(req.getAreaOverrideId()).ifPresent(asignacion::setAreaOverride);
        }

        asignacionRepository.save(asignacion);
        return ResponseEntity.ok("Asignación de turno creada exitosamente!");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> deleteAsignacion(@PathVariable Long id) {
        if (asignacionRepository.existsById(id)) {
            asignacionRepository.deleteById(id);
            return ResponseEntity.ok("Asignación eliminada exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }
}
