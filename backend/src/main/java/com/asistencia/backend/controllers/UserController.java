package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.reglas.ReglaJardineria;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/users")
public class UserController {
    @Autowired
    UsuarioRepository usuarioRepository;

    @Autowired
    com.asistencia.backend.repository.CategoriaRepository categoriaRepository;

    @Autowired
    com.asistencia.backend.repository.AreaRepository areaRepository;

    @Autowired
    PasswordEncoder encoder;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Usuario> getAllUsers(@RequestParam(required = false) String tipo) {
        List<Usuario> allUsers = usuarioRepository.findByEliminadoFalse();
        
        if ("sistema".equalsIgnoreCase(tipo)) {
            return allUsers.stream().filter(u -> u.getRoles().stream()
                    .anyMatch(r -> r.getNombre().equals("ROLE_ADMIN") || r.getNombre().equals("ROLE_SUPERVISOR")))
                    .toList();
        } else if ("personal".equalsIgnoreCase(tipo)) {
            return allUsers.stream().filter(u -> u.getRoles().stream()
                    .noneMatch(r -> r.getNombre().equals("ROLE_ADMIN") || r.getNombre().equals("ROLE_SUPERVISOR")))
                    .toList();
        }
        
        return allUsers;
    }

    @GetMapping("/sin-area")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Usuario> getUsersSinArea() {
        return usuarioRepository.findByEliminadoFalse().stream()
                .filter(u -> u.getRoles().stream()
                        .noneMatch(r -> r.getNombre().equals("ROLE_ADMIN") || r.getNombre().equals("ROLE_SUPERVISOR")))
                .filter(u -> u.getAreas() == null || u.getAreas().isEmpty())
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createUser(@RequestBody Usuario usuario) {
        if (usuarioRepository.existsByUsername(usuario.getUsername())) {
            return ResponseEntity.badRequest().body("Error: Nombre de usuario ya está en uso!");
        }

        if (usuario.getDni() != null && usuarioRepository.existsByDni(usuario.getDni())) {
            return ResponseEntity.badRequest().body("Error: DNI ya está registrado!");
        }

        usuario.setPassword(encoder.encode(usuario.getPassword()));
        usuario.setEliminado(false);

        // Asociar Categoría si fue enviada
        if (usuario.getCategoria() != null && usuario.getCategoria().getId() != null) {
            usuario.setCategoria(categoriaRepository.findById(usuario.getCategoria().getId()).orElse(null));
        }

        // RN-03: el personal de Jardinería descansa siempre los domingos
        if (ReglaJardineria.esJardinero(usuario)) {
            usuario.setDiaDescanso(ReglaJardineria.DIA_DESCANSO);
        }

        // Asociar Áreas si fueron enviadas
        if (usuario.getAreas() != null && !usuario.getAreas().isEmpty()) {
            java.util.Set<com.asistencia.backend.models.Area> areasManaged = new java.util.HashSet<>();
            for (com.asistencia.backend.models.Area a : usuario.getAreas()) {
                if (a.getId() != null) {
                    areaRepository.findById(a.getId()).ifPresent(areasManaged::add);
                }
            }
            usuario.setAreas(areasManaged);
        }

        usuarioRepository.save(usuario);

        return ResponseEntity.ok("User registered successfully!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateUser(@PathVariable Long id, @RequestBody Usuario updatedUsuario) {
        Optional<Usuario> userOpt = usuarioRepository.findById(id);
        if (userOpt.isPresent()) {
            Usuario user = userOpt.get();
            
            // Check username uniqueness if changed
            if (!user.getUsername().equals(updatedUsuario.getUsername()) && usuarioRepository.existsByUsername(updatedUsuario.getUsername())) {
                return ResponseEntity.badRequest().body("Error: Nombre de usuario ya está en uso!");
            }
            // Check DNI uniqueness if changed
            if (updatedUsuario.getDni() != null && !updatedUsuario.getDni().equals(user.getDni()) && usuarioRepository.existsByDni(updatedUsuario.getDni())) {
                return ResponseEntity.badRequest().body("Error: DNI ya está registrado!");
            }

            user.setNombres(updatedUsuario.getNombres());
            user.setApellidos(updatedUsuario.getApellidos());
            user.setDni(updatedUsuario.getDni());
            user.setTelefono(updatedUsuario.getTelefono());
            user.setUsername(updatedUsuario.getUsername());
            user.setDiaDescanso(updatedUsuario.getDiaDescanso());
            
            if (updatedUsuario.getPassword() != null && !updatedUsuario.getPassword().isEmpty()) {
                user.setPassword(encoder.encode(updatedUsuario.getPassword()));
            }

            // Si el formulario no envía roles, se conservan los actuales (evita dejar al usuario sin acceso)
            if (updatedUsuario.getRoles() != null) {
                user.setRoles(updatedUsuario.getRoles());
            }

            // Actualizar Categoría
            if (updatedUsuario.getCategoria() != null && updatedUsuario.getCategoria().getId() != null) {
                user.setCategoria(categoriaRepository.findById(updatedUsuario.getCategoria().getId()).orElse(null));
            } else {
                user.setCategoria(null);
            }

            // RN-03: el personal de Jardinería descansa siempre los domingos
            if (ReglaJardineria.esJardinero(user)) {
                user.setDiaDescanso(ReglaJardineria.DIA_DESCANSO);
            }

            // Actualizar Áreas
            if (updatedUsuario.getAreas() != null) {
                java.util.Set<com.asistencia.backend.models.Area> areasManaged = new java.util.HashSet<>();
                for (com.asistencia.backend.models.Area a : updatedUsuario.getAreas()) {
                    if (a.getId() != null) {
                        areaRepository.findById(a.getId()).ifPresent(areasManaged::add);
                    }
                }
                user.setAreas(areasManaged);
            } else {
                user.getAreas().clear();
            }

            usuarioRepository.save(user);

            return ResponseEntity.ok("User updated successfully!");
        }
        return ResponseEntity.notFound().build();
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> toggleUserStatus(@PathVariable Long id, @RequestBody Boolean status) {
        Optional<Usuario> userOpt = usuarioRepository.findById(id);
        if (userOpt.isPresent()) {
            Usuario user = userOpt.get();
            user.setActivo(status);
            usuarioRepository.save(user);
            return ResponseEntity.ok("User status updated!");
        }
        return ResponseEntity.notFound().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteUser(@PathVariable Long id) {
        Optional<Usuario> userOpt = usuarioRepository.findById(id);
        if (userOpt.isPresent()) {
            Usuario user = userOpt.get();
            user.setEliminado(true);
            usuarioRepository.save(user);
            return ResponseEntity.ok("User deleted logically!");
        }
        return ResponseEntity.notFound().build();
    }
}
