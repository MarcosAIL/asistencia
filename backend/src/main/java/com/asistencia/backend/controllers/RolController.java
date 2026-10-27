package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Privilegio;
import com.asistencia.backend.models.Rol;
import com.asistencia.backend.repository.PrivilegioRepository;
import com.asistencia.backend.repository.RolRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/roles")
public class RolController {
    @Autowired
    RolRepository rolRepository;

    @Autowired
    PrivilegioRepository privilegioRepository;

    // Lectura permitida al supervisor para el formulario de Personal (asigna solo roles operativos)
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Rol> getAllRoles() {
        return rolRepository.findAll();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createRol(@RequestBody Rol rol) {
        if (rolRepository.findByNombre(rol.getNombre()).isPresent()) {
            return ResponseEntity.badRequest().body("Error: Rol ya existe!");
        }
        rolRepository.save(rol);
        return ResponseEntity.ok("Rol registrado exitosamente!");
    }

    @GetMapping("/privilegios")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Privilegio> getAllPrivilegios() {
        return privilegioRepository.findAll();
    }

    @PutMapping("/{id}/privilegios")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateRolPrivilegios(@PathVariable Integer id, @RequestBody List<Integer> privilegioIds) {
        Optional<Rol> rolOpt = rolRepository.findById(id);
        if (rolOpt.isPresent()) {
            Rol rol = rolOpt.get();
            Set<Privilegio> privilegios = new HashSet<>(privilegioRepository.findAllById(privilegioIds));
            rol.setPrivilegios(privilegios);
            rolRepository.save(rol);
            return ResponseEntity.ok("Privilegios del rol actualizados!");
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping("/privilegios")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createPrivilegio(@RequestBody Privilegio privilegio) {
        if (privilegioRepository.findByNombre(privilegio.getNombre()).isPresent()) {
            return ResponseEntity.badRequest().body("Error: Privilegio ya existe!");
        }
        privilegioRepository.save(privilegio);
        return ResponseEntity.ok("Privilegio registrado exitosamente!");
    }
}
