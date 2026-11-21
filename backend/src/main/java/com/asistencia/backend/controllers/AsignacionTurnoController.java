package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.AsignacionTurnoRequest;
import com.asistencia.backend.reglas.ReglaJardineria;
import com.asistencia.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;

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

    @Autowired
    private PlantillaHorarioRepository plantillaRepository;

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<AsignacionTurno> getAllAsignaciones() {
        return asignacionRepository.findAll();
    }

    // Admin/supervisor consultan a cualquiera; operarios y volantes solo su propia programación
    @GetMapping("/usuario/{usuarioId}")
    public ResponseEntity<?> getAsignacionesByUsuario(@PathVariable Long usuarioId, Authentication authentication) {
        boolean esGestor = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_SUPERVISOR"));
        Usuario usuario = usuarioRepository.findById(usuarioId).orElse(null);
        if (usuario == null) return ResponseEntity.ok(List.of());
        if (!esGestor && !usuario.getUsername().equals(authentication.getName())) {
            return ResponseEntity.status(403).body("Solo puedes consultar tu propia programación de turnos.");
        }
        return ResponseEntity.ok(asignacionRepository.findByUsuario(usuario));
    }

    @GetMapping("/mias")
    public List<AsignacionTurno> getMisAsignaciones(Authentication authentication) {
        return usuarioRepository.findByUsername(authentication.getName())
                .map(asignacionRepository::findByUsuario)
                .orElse(List.of());
    }

    @GetMapping("/volantes")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<AsignacionTurno> getAsignacionesVolantes() {
        return asignacionRepository.findDeVolantes();
    }

    private String obtenerNombreDiaSemana(java.time.DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case MONDAY -> "LUNES";
            case TUESDAY -> "MARTES";
            case WEDNESDAY -> "MIERCOLES";
            case THURSDAY -> "JUEVES";
            case FRIDAY -> "VIERNES";
            case SATURDAY -> "SABADO";
            case SUNDAY -> "DOMINGO";
        };
    }

    // "Miércoles" -> "MIERCOLES": mismo formato que obtenerNombreDiaSemana
    private String normalizarDia(String dia) {
        return Normalizer.normalize(dia.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase();
    }

    private boolean esDiaDescanso(LocalDate fecha, String diaConfigurado) {
        if (diaConfigurado == null || diaConfigurado.trim().isEmpty()) {
            return false;
        }
        String diaFecha = obtenerNombreDiaSemana(fecha.getDayOfWeek());
        return diaFecha.equalsIgnoreCase(diaConfigurado.trim());
    }

    /**
     * Un turno adicional el mismo día es posible en casos excepcionales: no puede repetir el mismo turno,
     * no puede cruzarse en horario con otro turno (incluido el nocturno del día anterior o siguiente)
     * y exige una justificación. Devuelve el motivo del rechazo o null si es válido.
     */
    private String validarTurnoAdicional(Usuario usuario, Turno turno, java.time.LocalDate fecha, Long idExcluir, String justificacion) {
        java.time.LocalDateTime inicio = java.time.LocalDateTime.of(fecha, turno.getHoraInicio());
        java.time.LocalDateTime fin = inicio.plusMinutes(turno.duracionMinutos());
        boolean hayOtroEseDia = false;
        for (java.time.LocalDate dia : List.of(fecha.minusDays(1), fecha, fecha.plusDays(1))) {
            for (AsignacionTurno otra : asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(usuario, dia)) {
                if (otra.getId().equals(idExcluir)) continue;
                if (dia.equals(fecha)) {
                    hayOtroEseDia = true;
                    if (otra.getTurno().getId().equals(turno.getId())) {
                        return "El trabajador " + usuario.getNombres() + " " + usuario.getApellidos() + " ya tiene el turno "
                                + turno.getNombre() + " el " + fecha + ".";
                    }
                }
                java.time.LocalDateTime oInicio = java.time.LocalDateTime.of(dia, otra.getTurno().getHoraInicio());
                java.time.LocalDateTime oFin = oInicio.plusMinutes(otra.getTurno().duracionMinutos());
                if (inicio.isBefore(oFin) && oInicio.isBefore(fin)) {
                    return "El turno " + turno.getNombre() + " se cruza en horario con el turno " + otra.getTurno().getNombre()
                            + " del " + dia + " (" + otra.getTurno().getHoraInicio() + " - " + otra.getTurno().getHoraFin() + ").";
                }
            }
        }
        if (hayOtroEseDia && (justificacion == null || justificacion.trim().isEmpty())) {
            return "TURNO_ADICIONAL: el trabajador ya tiene otro turno el " + fecha
                    + ". Para asignarle un turno adicional (caso excepcional) escriba una justificación.";
        }
        return null;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> createAsignacion(@RequestBody AsignacionTurnoRequest req) {
        Optional<Usuario> usuarioOpt = usuarioRepository.findById(req.getUsuarioId());
        Optional<Turno> turnoOpt = turnoRepository.findById(req.getTurnoId());
        
        if (usuarioOpt.isEmpty() || turnoOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Usuario o Turno no válidos");
        }
        Usuario usuario = usuarioOpt.get();

        if (req.getFecha() == null) {
            return ResponseEntity.badRequest().body("La fecha de la asignación es obligatoria.");
        }
        // Normalmente un turno por día; un turno adicional es excepcional y se valida aparte
        String rechazoTurnoExtra = validarTurnoAdicional(usuario, turnoOpt.get(), req.getFecha(), null, req.getJustificacion());
        if (rechazoTurnoExtra != null) {
            return ResponseEntity.badRequest().body(rechazoTurnoExtra);
        }

        // RN-03: Régimen fijo de Jardinería (solo turno mañana, descanso dominical inalterable)
        String rechazoJardineria = ReglaJardineria.validarAsignacion(usuario, turnoOpt.get(), req.getFecha());
        if (rechazoJardineria != null) {
            return ResponseEntity.badRequest().body(rechazoJardineria);
        }

        // RF10: Advertencia restrictiva para personal volante en su día de descanso
        boolean esVolante = usuario.getRoles().stream().anyMatch(r -> "ROLE_VOLANTE".equalsIgnoreCase(r.getNombre()));
        String diaDescanso = usuario.getDiaDescanso() != null ? usuario.getDiaDescanso() : (esVolante ? "MARTES" : null);

        if (diaDescanso != null && esDiaDescanso(req.getFecha(), diaDescanso)) {
            if (req.getJustificacion() == null || req.getJustificacion().trim().isEmpty()) {
                return ResponseEntity.badRequest().body("ADVERTENCIA_RESTRICTIVA: La fecha " + req.getFecha() 
                        + " coincide con el día de descanso preferencial (" + diaDescanso + ") del trabajador "
                        + usuario.getNombres() + ". Se requiere una justificación obligatoria para programar este turno (RF10).");
            }
        }

        AsignacionTurno asignacion = new AsignacionTurno();
        asignacion.setUsuario(usuario);
        asignacion.setTurno(turnoOpt.get());
        asignacion.setFecha(req.getFecha());
        asignacion.setJustificacion(req.getJustificacion());

        if (req.getSedeOverrideId() != null) {
            sedeRepository.findById(req.getSedeOverrideId()).ifPresent(asignacion::setSedeOverride);
        }
        if (req.getAreaOverrideId() != null) {
            areaRepository.findById(req.getAreaOverrideId()).ifPresent(asignacion::setAreaOverride);
        }

        asignacionRepository.save(asignacion);
        return ResponseEntity.ok("Asignación de turno creada exitosamente!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> updateAsignacion(@PathVariable Long id, @RequestBody AsignacionTurnoRequest req) {
        Optional<AsignacionTurno> asigOpt = asignacionRepository.findById(id);
        if (asigOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<Usuario> usuarioOpt = usuarioRepository.findById(req.getUsuarioId());
        Optional<Turno> turnoOpt = turnoRepository.findById(req.getTurnoId());
        if (usuarioOpt.isEmpty() || turnoOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Usuario o Turno no válidos");
        }
        Usuario usuario = usuarioOpt.get();

        if (req.getFecha() == null) {
            return ResponseEntity.badRequest().body("La fecha de la asignación es obligatoria.");
        }
        String rechazoTurnoExtra = validarTurnoAdicional(usuario, turnoOpt.get(), req.getFecha(), id, req.getJustificacion());
        if (rechazoTurnoExtra != null) {
            return ResponseEntity.badRequest().body(rechazoTurnoExtra);
        }

        // RN-03: Régimen fijo de Jardinería
        String rechazoJardineria = ReglaJardineria.validarAsignacion(usuario, turnoOpt.get(), req.getFecha());
        if (rechazoJardineria != null) {
            return ResponseEntity.badRequest().body(rechazoJardineria);
        }

        boolean esVolante = usuario.getRoles().stream().anyMatch(r -> "ROLE_VOLANTE".equalsIgnoreCase(r.getNombre()));
        String diaDescanso = usuario.getDiaDescanso() != null ? usuario.getDiaDescanso() : (esVolante ? "MARTES" : null);

        if (diaDescanso != null && esDiaDescanso(req.getFecha(), diaDescanso)) {
            if (req.getJustificacion() == null || req.getJustificacion().trim().isEmpty()) {
                return ResponseEntity.badRequest().body("ADVERTENCIA_RESTRICTIVA: La fecha " + req.getFecha() 
                        + " coincide con el día de descanso preferencial (" + diaDescanso + ") del trabajador "
                        + usuario.getNombres() + ". Se requiere una justificación obligatoria para programar este turno (RF10).");
            }
        }

        AsignacionTurno asignacion = asigOpt.get();
        asignacion.setUsuario(usuario);
        asignacion.setTurno(turnoOpt.get());
        asignacion.setFecha(req.getFecha());
        asignacion.setJustificacion(req.getJustificacion());

        if (req.getSedeOverrideId() != null) {
            sedeRepository.findById(req.getSedeOverrideId()).ifPresent(asignacion::setSedeOverride);
        } else {
            asignacion.setSedeOverride(null);
        }

        if (req.getAreaOverrideId() != null) {
            areaRepository.findById(req.getAreaOverrideId()).ifPresent(asignacion::setAreaOverride);
        } else {
            asignacion.setAreaOverride(null);
        }

        asignacionRepository.save(asignacion);
        return ResponseEntity.ok("Asignación de turno actualizada exitosamente!");
    }

    @PostMapping("/masiva")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> planificarMasiva(@jakarta.validation.Valid @RequestBody com.asistencia.backend.payload.request.PlanificacionMasivaRequest req) {
        if (req.getFechaInicio().isAfter(req.getFechaFin())) {
            return ResponseEntity.badRequest().body("La fecha de inicio no puede ser posterior a la fecha de fin.");
        }

        // RF08: con plantilla, el turno y los días laborables los define la plantilla
        PlantillaHorario plantilla = null;
        Set<String> diasLaborables = null;
        if (req.getPlantillaId() != null) {
            plantilla = plantillaRepository.findById(req.getPlantillaId()).orElse(null);
            if (plantilla == null || !Boolean.TRUE.equals(plantilla.getActiva())) {
                return ResponseEntity.badRequest().body("La plantilla de horario seleccionada no existe o está inactiva.");
            }
            req.setTurnoId(plantilla.getTurno().getId());
            if (plantilla.getDiasLaborables() != null && !plantilla.getDiasLaborables().isBlank()) {
                diasLaborables = new HashSet<>();
                for (String d : plantilla.getDiasLaborables().split(",")) {
                    if (!d.isBlank()) diasLaborables.add(normalizarDia(d));
                }
            }
        }

        Optional<Area> areaOpt = areaRepository.findById(req.getAreaId());
        Optional<Turno> turnoOpt = turnoRepository.findById(req.getTurnoId());
        if (areaOpt.isEmpty() || turnoOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Área o Turno no válidos");
        }
        Area area = areaOpt.get();
        Turno turno = turnoOpt.get();

        // Obtener todos los trabajadores que pertenezcan a esta área
        List<Usuario> usuariosDelArea = usuarioRepository.findByEliminadoFalse().stream()
                .filter(u -> u.getActivo() != null && u.getActivo())
                .filter(u -> u.getAreas() != null && u.getAreas().stream().anyMatch(a -> a.getId().equals(area.getId())))
                .toList();

        if (usuariosDelArea.isEmpty()) {
            return ResponseEntity.badRequest().body("No se encontraron trabajadores asignados al área: " + area.getNombre());
        }

        int creadas = 0;
        int omitidasPorDescanso = 0;
        int omitidasPorPlantilla = 0;
        List<String> jardinerosExcluidos = new java.util.ArrayList<>();
        boolean turnoEsManana = ReglaJardineria.esTurnoManana(turno);

        for (Usuario user : usuariosDelArea) {
            // RN-03: los jardineros solo reciben turnos de mañana y nunca se les programa domingo
            boolean esJardinero = ReglaJardineria.esJardinero(user);
            if (esJardinero && !turnoEsManana) {
                jardinerosExcluidos.add(user.getNombres() + " " + user.getApellidos());
                continue;
            }

            boolean esVolante = user.getRoles().stream().anyMatch(r -> "ROLE_VOLANTE".equalsIgnoreCase(r.getNombre()));
            String diaDescanso = esJardinero ? ReglaJardineria.DIA_DESCANSO
                    : (user.getDiaDescanso() != null ? user.getDiaDescanso() : (esVolante ? "MARTES" : "DOMINGO"));

            LocalDate fechaActual = req.getFechaInicio();
            while (!fechaActual.isAfter(req.getFechaFin())) {
                // RF08: los días que la plantilla no marca como laborables no se programan
                if (diasLaborables != null && !diasLaborables.contains(obtenerNombreDiaSemana(fechaActual.getDayOfWeek()))) {
                    omitidasPorPlantilla++;
                    fechaActual = fechaActual.plusDays(1);
                    continue;
                }

                boolean coincideDescanso = esDiaDescanso(fechaActual, diaDescanso);

                if (coincideDescanso && (esJardinero || Boolean.TRUE.equals(req.getOmitirDiasDescanso()))) {
                    omitidasPorDescanso++;
                    fechaActual = fechaActual.plusDays(1);
                    continue;
                }

                // La planificación masiva no agrega turnos adicionales: solo llena días sin turno
                if (!asignacionRepository.existsByUsuarioAndFecha(user, fechaActual)) {
                    AsignacionTurno nueva = new AsignacionTurno();
                    nueva.setUsuario(user);
                    nueva.setTurno(turno);
                    nueva.setFecha(fechaActual);
                    nueva.setAreaOverride(area);
                    nueva.setSedeOverride(area.getSede());
                    if (coincideDescanso) {
                        nueva.setJustificacion(req.getJustificacion() != null ? req.getJustificacion() : "Programación masiva en descanso autorizada");
                    }
                    asignacionRepository.save(nueva);
                    creadas++;
                }

                fechaActual = fechaActual.plusDays(1);
            }
        }

        return ResponseEntity.ok("Planificación masiva completada: " + creadas + " asignaciones creadas. "
                + (plantilla != null ? "Plantilla aplicada: " + plantilla.getNombre() + " (" + omitidasPorPlantilla + " días no laborables omitidos). " : "")
                + (omitidasPorDescanso > 0 ? "(" + omitidasPorDescanso + " días de descanso omitidos respetando jornada). " : "")
                + (jardinerosExcluidos.isEmpty() ? "" : "Excluidos por régimen de Jardinería (solo turno mañana, RN-03): "
                        + String.join(", ", jardinerosExcluidos) + "."));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> deleteAsignacion(@PathVariable Long id) {
        Optional<AsignacionTurno> asignacion = asignacionRepository.findById(id);
        if (asignacion.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        // Las asistencias ya registradas en ese turno no se pierden: quedan como registro del día
        for (Asistencia a : asistenciaRepository.findByAsignacion(asignacion.get())) {
            a.setAsignacion(null);
            asistenciaRepository.save(a);
        }
        asignacionRepository.delete(asignacion.get());
        return ResponseEntity.ok("Asignación eliminada exitosamente!");
    }
}
