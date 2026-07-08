package com.asistencia.backend;

import com.asistencia.backend.models.Privilegio;
import com.asistencia.backend.models.Rol;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.PrivilegioRepository;
import com.asistencia.backend.repository.RolRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class DataSeeder implements CommandLineRunner {

    @Autowired
    PrivilegioRepository privilegioRepository;

    @Autowired
    RolRepository rolRepository;

    @Autowired
    UsuarioRepository usuarioRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void run(String... args) throws Exception {
        // Inicializar Privilegios
        if (privilegioRepository.count() == 0) {
            privilegioRepository.save(new Privilegio("LEER_USUARIOS", "Permite ver la lista de usuarios del sistema", "/dashboard/usuarios"));
            privilegioRepository.save(new Privilegio("EDITAR_USUARIOS", "Permite crear, editar y eliminar usuarios", "/dashboard/usuarios/edit"));
            privilegioRepository.save(new Privilegio("LEER_ROLES", "Permite ver los roles del sistema", "/dashboard/seguridad/roles"));
            privilegioRepository.save(new Privilegio("EDITAR_ROLES", "Permite gestionar roles", "/dashboard/seguridad/roles/edit"));
            privilegioRepository.save(new Privilegio("LEER_PERMISOS", "Permite ver y crear permisos", "/dashboard/seguridad/permisos"));
            privilegioRepository.save(new Privilegio("LEER_SEDES", "Permite listar las sedes y áreas de trabajo", "/dashboard/sedes"));
            privilegioRepository.save(new Privilegio("EDITAR_SEDES", "Permite agregar y modificar sedes y áreas", "/dashboard/sedes/edit"));
            
            // Permisos de personal y turnos
            privilegioRepository.save(new Privilegio("LEER_CATEGORIAS", "Permite ver las categorías de empleados", "/dashboard/categorias"));
            privilegioRepository.save(new Privilegio("EDITAR_CATEGORIAS", "Permite gestionar las categorías", "/dashboard/categorias/edit"));
            privilegioRepository.save(new Privilegio("LEER_TURNOS", "Permite listar los turnos de trabajo", "/dashboard/turnos"));
            privilegioRepository.save(new Privilegio("EDITAR_TURNOS", "Permite crear y modificar turnos", "/dashboard/turnos/edit"));
            privilegioRepository.save(new Privilegio("LEER_ASIGNACIONES", "Permite ver la programación de turnos de los empleados", "/dashboard/asignaciones"));
            privilegioRepository.save(new Privilegio("EDITAR_ASIGNACIONES", "Permite asignar turnos a los empleados", "/dashboard/asignaciones/edit"));

            // Permisos de asistencia e incidencias
            privilegioRepository.save(new Privilegio("LEER_ASISTENCIA", "Permite consultar los reportes y tareos de asistencia", "/dashboard/asistencia"));
            privilegioRepository.save(new Privilegio("EDITAR_ASISTENCIA", "Permite modificar manualmente la marcación de un operario (crea auditoría)", "/dashboard/asistencia/edit"));
            privilegioRepository.save(new Privilegio("LEER_INCIDENCIAS", "Permite ver el registro de incidencias reportadas", "/dashboard/incidencias"));
            privilegioRepository.save(new Privilegio("LEER_AUDITORIA", "Permite ver el registro inmutable de cambios en marcaciones", "/dashboard/auditoria"));
            
            System.out.println("Privilegios inicializados en la base de datos.");
        }

        // Inicializar Roles
        if (rolRepository.count() == 0) {
            Rol adminRole = new Rol("ROLE_ADMIN");
            // Asignar todos los privilegios al admin
            adminRole.setPrivilegios(new HashSet<>(privilegioRepository.findAll()));
            rolRepository.save(adminRole);

            rolRepository.save(new Rol("ROLE_SUPERVISOR"));
            rolRepository.save(new Rol("ROLE_OPERARIO"));
            rolRepository.save(new Rol("ROLE_VOLANTE"));
            System.out.println("Roles inicializados en la base de datos.");
        }

        // Inicializar Usuario Admin
        if (!usuarioRepository.existsByUsername("admin")) {
            Usuario admin = new Usuario(
                    "admin",
                    passwordEncoder.encode("admin123"),
                    "Administrador",
                    "Principal",
                    "00000000",
                    "000000000"
            );
            
            Set<Rol> roles = new HashSet<>();
            Rol adminRole = rolRepository.findByNombre("ROLE_ADMIN")
                    .orElseThrow(() -> new RuntimeException("Error: Rol no encontrado."));
            roles.add(adminRole);
            
            admin.setRoles(roles);
            usuarioRepository.save(admin);
            
            System.out.println("Usuario administrador por defecto creado: admin / admin123");
        }
    }
}
