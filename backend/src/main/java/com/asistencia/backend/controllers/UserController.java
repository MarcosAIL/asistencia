package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Usuario;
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
            
            if (updatedUsuario.getPassword() != null && !updatedUsuario.getPassword().isEmpty()) {
                user.setPassword(encoder.encode(updatedUsuario.getPassword()));
            }

            user.setRoles(updatedUsuario.getRoles());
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
