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
    com.asistencia.backend.repository.CategoriaRepository categoriaRepository;

    @Autowired
    com.asistencia.backend.repository.TurnoRepository turnoRepository;

    @Autowired
    com.asistencia.backend.repository.PlantillaHorarioRepository plantillaRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    // Contraseña inicial del admin: en el VPS se define con la variable de entorno ADMIN_PASSWORD
    @org.springframework.beans.factory.annotation.Value("${app.admin.password-inicial:admin123}")
    String adminPasswordInicial;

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

        // Privilegio del kiosco de QR dinámico (RF11); se crea también en bases de datos ya existentes
        if (privilegioRepository.findByNombre("VER_QR_KIOSCO").isEmpty()) {
            privilegioRepository.save(new Privilegio("VER_QR_KIOSCO", "Permite ver, imprimir y actualizar el QR de respaldo (sin internet) de una sede", "/dashboard/qr-kiosco"));
            System.out.println("Privilegio VER_QR_KIOSCO creado.");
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

        // Inicializar Categorías Hospitalarias por defecto
        if (categoriaRepository.count() == 0) {
            categoriaRepository.save(new com.asistencia.backend.models.Categoria("Limpieza Hospitalaria", "Personal encargado de higiene y limpieza de áreas"));
            categoriaRepository.save(new com.asistencia.backend.models.Categoria("Jardinería y Áreas Verdes", "Cuidado y mantenimiento de jardines y exteriores"));
            categoriaRepository.save(new com.asistencia.backend.models.Categoria("Mantenimiento Técnico", "Mantenimiento eléctrico, gasfitería e infraestructura"));
            categoriaRepository.save(new com.asistencia.backend.models.Categoria("Desinfección y Bioseguridad", "Protocolos de sanitización en áreas críticas"));
            System.out.println("Categorías hospitalarias inicializadas.");
        }

        // Inicializar Turnos Hospitalarios por defecto
        if (turnoRepository.count() == 0) {
            com.asistencia.backend.models.Turno tManana = new com.asistencia.backend.models.Turno();
            tManana.setNombre("Turno Mañana (Hospital)");
            tManana.setHoraInicio(java.time.LocalTime.of(7, 0));
            tManana.setHoraFin(java.time.LocalTime.of(15, 0));
            tManana.setEsNocturno(false);
            turnoRepository.save(tManana);

            com.asistencia.backend.models.Turno tTarde = new com.asistencia.backend.models.Turno();
            tTarde.setNombre("Turno Tarde (Hospital)");
            tTarde.setHoraInicio(java.time.LocalTime.of(13, 0));
            tTarde.setHoraFin(java.time.LocalTime.of(21, 0));
            tTarde.setEsNocturno(false);
            turnoRepository.save(tTarde);

            com.asistencia.backend.models.Turno tNoche = new com.asistencia.backend.models.Turno();
            tNoche.setNombre("Turno Noche (Guardia Hospitalaria)");
            tNoche.setHoraInicio(java.time.LocalTime.of(19, 0));
            tNoche.setHoraFin(java.time.LocalTime.of(7, 0));
            tNoche.setEsNocturno(true);
            turnoRepository.save(tNoche);

            System.out.println("Turnos hospitalarios inicializados.");

            // Inicializar Plantillas de Horarios predefinidas (RF08)
            if (plantillaRepository.count() == 0) {
                plantillaRepository.save(new com.asistencia.backend.models.PlantillaHorario(
                    "Jardinería y Áreas Verdes 6x1", 
                    "Turno mañana permanente y descanso dominical para puestos operativos de jardinería",
                    tManana,
                    "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES,SABADO",
                    "DOMINGO"
                ));

                plantillaRepository.save(new com.asistencia.backend.models.PlantillaHorario(
                    "Limpieza General Hospitalaria 6x1", 
                    "Horario matutino continuo con descanso dominical",
                    tManana,
                    "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES,SABADO",
                    "DOMINGO"
                ));

                plantillaRepository.save(new com.asistencia.backend.models.PlantillaHorario(
                    "Guardia Nocturna Especializada", 
                    "Turno nocturno de vigilancia y desinfección",
                    tNoche,
                    "LUNES,MIERCOLES,VIERNES",
                    "MARTES"
                ));

                System.out.println("Plantillas de horarios predefinidos inicializadas.");
            }
        }

        // Inicializar Usuario Admin
        if (!usuarioRepository.existsByUsername("admin")) {
            Usuario admin = new Usuario(
                    "admin",
                    passwordEncoder.encode(adminPasswordInicial),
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
            
            System.out.println("Usuario administrador por defecto creado: admin (cambie la contraseña tras el primer ingreso)");
        }
    }
}
