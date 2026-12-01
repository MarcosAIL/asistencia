package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Rol;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.reglas.ReglaJardineria;
import com.asistencia.backend.repository.RolRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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

    @Autowired
    RolRepository rolRepository;

    // El supervisor solo gestiona personal operativo; los usuarios administrativos son exclusivos del ADMIN
    private static final Set<String> ROLES_OPERATIVOS = Set.of("ROLE_OPERARIO", "ROLE_VOLANTE");

    private boolean esAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private boolean esUsuarioAdministrativo(Usuario usuario) {
        return usuario.getRoles().stream()
                .anyMatch(r -> "ROLE_ADMIN".equals(r.getNombre()) || "ROLE_SUPERVISOR".equals(r.getNombre()));
    }

    // Resuelve los roles enviados por id contra la BD (no se confía en el nombre que llega en el JSON).
    // Devuelve null si algún rol no existe o, para un supervisor, si no es un rol operativo.
    private Set<Rol> resolverRoles(Set<Rol> rolesPedidos, boolean admin) {
        Set<Rol> roles = new HashSet<>();
        for (Rol r : rolesPedidos) {
            Rol rol = r.getId() != null ? rolRepository.findById(r.getId()).orElse(null) : null;
            if (rol == null || (!admin && !ROLES_OPERATIVOS.contains(rol.getNombre()))) {
                return null;
            }
            roles.add(rol);
        }
        return roles;
    }

    private static final String MSG_SOLO_OPERATIVOS =
            "Un supervisor solo puede registrar y editar personal operario o volante.";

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
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> createUser(@RequestBody Usuario usuario, Authentication authentication) {
        Set<Rol> roles = resolverRoles(usuario.getRoles() != null ? usuario.getRoles() : Set.of(), esAdmin(authentication));
        if (roles == null) {
            return ResponseEntity.status(403).body(esAdmin(authentication) ? "Error: Rol no válido." : MSG_SOLO_OPERATIVOS);
        }
        usuario.setRoles(roles);

        if (usuarioRepository.existsByUsername(usuario.getUsername())) {
            return ResponseEntity.badRequest().body("Error: Nombre de usuario ya está en uso!");
        }

        if (usuario.getDni() != null && usuarioRepository.existsByDni(usuario.getDni())) {
            return ResponseEntity.badRequest().body("Error: DNI ya está registrado!");
        }

        usuario.setPassword(encoder.encode(usuario.getPassword()));
        usuario.setDebeCambiarPassword(true);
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
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> updateUser(@PathVariable Long id, @RequestBody Usuario updatedUsuario, Authentication authentication) {
        Optional<Usuario> userOpt = usuarioRepository.findById(id);
        if (userOpt.isPresent()) {
            Usuario user = userOpt.get();
            boolean admin = esAdmin(authentication);
            if (!admin && esUsuarioAdministrativo(user)) {
                return ResponseEntity.status(403).body(MSG_SOLO_OPERATIVOS);
            }
            Set<Rol> rolesNuevos = null;
            if (updatedUsuario.getRoles() != null) {
                rolesNuevos = resolverRoles(updatedUsuario.getRoles(), admin);
                if (rolesNuevos == null) {
                    return ResponseEntity.status(403).body(admin ? "Error: Rol no válido." : MSG_SOLO_OPERATIVOS);
                }
            }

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
            user.setFechaIngreso(updatedUsuario.getFechaIngreso());
            user.setTipoContrato(updatedUsuario.getTipoContrato());
            user.setBanco(updatedUsuario.getBanco());
            user.setNumeroCuenta(updatedUsuario.getNumeroCuenta());
            user.setRegimenPensionario(updatedUsuario.getRegimenPensionario());
            // Guardar al usuario desde la pantalla de edición también lo desbloquea
            user.setIntentosFallidos(0);
            user.setBloqueadoHasta(null);
            
            if (updatedUsuario.getPassword() != null && !updatedUsuario.getPassword().isEmpty()) {
                user.setPassword(encoder.encode(updatedUsuario.getPassword()));
                user.setDebeCambiarPassword(true); // la conoce quien la escribió: el trabajador debe cambiarla
            }

            // Si el formulario no envía roles, se conservan los actuales (evita dejar al usuario sin acceso)
            if (rolesNuevos != null) {
                user.setRoles(rolesNuevos);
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
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> toggleUserStatus(@PathVariable Long id, @RequestBody Boolean status, Authentication authentication) {
        Optional<Usuario> userOpt = usuarioRepository.findById(id);
        if (userOpt.isPresent()) {
            Usuario user = userOpt.get();
            if (!esAdmin(authentication) && esUsuarioAdministrativo(user)) {
                return ResponseEntity.status(403).body(MSG_SOLO_OPERATIVOS);
            }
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
