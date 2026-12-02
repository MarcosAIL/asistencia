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

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(DataSeeder.class);

    @Autowired
    PrivilegioRepository privilegioRepository;

    @Autowired
    RolRepository rolRepository;

    @Autowired
    UsuarioRepository usuarioRepository;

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
            privilegioRepository.save(new Privilegio("LEER_TURNOS", "Permite listar los turnos de trabajo", "/dashboard/turnos"));
            privilegioRepository.save(new Privilegio("EDITAR_TURNOS", "Permite crear y modificar turnos", "/dashboard/turnos/edit"));
            privilegioRepository.save(new Privilegio("LEER_ASIGNACIONES", "Permite ver la programación de turnos de los empleados", "/dashboard/asignaciones"));
            privilegioRepository.save(new Privilegio("EDITAR_ASIGNACIONES", "Permite asignar turnos a los empleados", "/dashboard/asignaciones/edit"));

            // Permisos de asistencia e incidencias
            privilegioRepository.save(new Privilegio("LEER_ASISTENCIA", "Permite consultar los reportes y tareos de asistencia", "/dashboard/asistencia"));
            privilegioRepository.save(new Privilegio("EDITAR_ASISTENCIA", "Permite modificar manualmente la marcación de un operario (crea auditoría)", "/dashboard/asistencia/edit"));
            privilegioRepository.save(new Privilegio("LEER_INCIDENCIAS", "Permite ver el registro de incidencias reportadas", "/dashboard/incidencias"));
            privilegioRepository.save(new Privilegio("LEER_AUDITORIA", "Permite ver el registro inmutable de cambios en marcaciones", "/dashboard/auditoria"));
            
            log.info("Privilegios inicializados en la base de datos.");
        }

        // Privilegio de la pantalla "QR de la Sede". Antes se llamaba VER_QR_KIOSCO (/dashboard/qr-kiosco):
        // en bases de datos existentes se renombra, así los roles que lo tenían lo conservan.
        String descripcionQr = "Permite ver, imprimir y actualizar el QR de respaldo (sin internet) y la tolerancia de una sede";
        privilegioRepository.findByNombre("VER_QR_KIOSCO").ifPresent(viejo -> {
            viejo.setNombre("VER_QR_SEDE");
            viejo.setUrl("/dashboard/qr-sede");
            viejo.setDescripcion(descripcionQr);
            privilegioRepository.save(viejo);
            log.info("Privilegio VER_QR_KIOSCO renombrado a VER_QR_SEDE.");
        });
        if (privilegioRepository.findByNombre("VER_QR_SEDE").isEmpty()) {
            privilegioRepository.save(new Privilegio("VER_QR_SEDE", descripcionQr, "/dashboard/qr-sede"));
            log.info("Privilegio VER_QR_SEDE creado.");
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
            log.info("Roles inicializados en la base de datos.");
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

            log.info("Turnos hospitalarios inicializados.");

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

                log.info("Plantillas de horarios predefinidos inicializadas.");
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
            
            log.info("Usuario administrador por defecto creado: admin (cambie la contraseña tras el primer ingreso)");
        }
    }
}
