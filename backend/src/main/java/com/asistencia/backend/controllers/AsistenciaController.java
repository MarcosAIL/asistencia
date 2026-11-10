package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.AuditoriaAsistencia;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.payload.request.AsistenciaUpdateRequest;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.AuditoriaAsistenciaRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/asistencias")
public class AsistenciaController {

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @Autowired
    private AuditoriaAsistenciaRepository auditoriaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Asistencia> getAllAsistencias() {
        return asistenciaRepository.findAll();
    }

    @GetMapping("/auditoria")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<AuditoriaAsistencia> getAuditoria() {
        return auditoriaRepository.findAllByOrderByFechaModificacionDesc();
    }

    @GetMapping("/{id}/auditoria")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<AuditoriaAsistencia> getAuditoriaByAsistencia(@PathVariable Long id) {
        return auditoriaRepository.findByAsistenciaIdOrderByFechaModificacionDesc(id);
    }

    @PostMapping
    @Transactional // la asistencia y su auditoría se guardan juntas o no se guarda ninguna
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> createAsistenciaManual(@jakarta.validation.Valid @RequestBody com.asistencia.backend.payload.request.AsistenciaManualCreateRequest req,
                                                    Authentication authentication) {
        if (req.getMotivoJustificacion() == null || req.getMotivoJustificacion().trim().isEmpty()) {
            return ResponseEntity.badRequest().body("El motivo de justificación es mandatorio para registrar asistencia manual (RF17/RF18).");
        }

        String username = authentication.getName();
        Usuario supervisor = usuarioRepository.findByUsername(username).orElse(null);
        if (supervisor == null) {
            return ResponseEntity.status(403).body("Supervisor no autenticado");
        }

        Optional<Usuario> usuarioOpt = usuarioRepository.findById(req.getUsuarioId());
        if (usuarioOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Usuario no encontrado con ID: " + req.getUsuarioId());
        }
        Usuario usuario = usuarioOpt.get();

        // Verificar si ya existe marcación para esa fecha
        Optional<Asistencia> existenteOpt = asistenciaRepository.findByUsuarioAndFecha(usuario, req.getFecha());
        Asistencia asistencia;
        String valorAnt = "NO_EXISTIA";

        if (existenteOpt.isPresent()) {
            asistencia = existenteOpt.get();
            valorAnt = "Estado: " + asistencia.getEstado() + ", Entrada: " + asistencia.getHoraEntrada() + ", Salida: " + asistencia.getHoraSalida();
        } else {
            asistencia = new Asistencia();
            asistencia.setUsuario(usuario);
            asistencia.setFecha(req.getFecha());
        }

        asistencia.setHoraEntrada(req.getHoraEntrada());
        asistencia.setHoraSalida(req.getHoraSalida());
        asistencia.setEstado(req.getEstado());
        asistencia.setMotivoJustificacion(req.getMotivoJustificacion());
        asistencia.setTipoAusencia("JUSTIFICADO".equalsIgnoreCase(req.getEstado()) ? normalizarTipo(req.getTipoAusencia()) : null);
        asistencia.setObservacion(textoOpcional(req.getObservacion()));
        asistenciaRepository.save(asistencia);

        // Registrar auditoría inmutable
        AuditoriaAsistencia auditoria = new AuditoriaAsistencia();
        auditoria.setAsistencia(asistencia);
        auditoria.setSupervisorResponsable(supervisor);
        auditoria.setFechaModificacion(LocalDateTime.now());
        auditoria.setCampoModificado(existenteOpt.isPresent() ? "SOBREESCRITURA_MANUAL" : "CREACION_MANUAL");
        auditoria.setValorAnterior(valorAnt);
        auditoria.setValorNuevo("Estado: " + req.getEstado() + ", Entrada: " + req.getHoraEntrada() + ", Salida: " + req.getHoraSalida());
        auditoria.setMotivoCambio(req.getMotivoJustificacion());
        auditoriaRepository.save(auditoria);

        // Se devuelve el id para que el frontend pueda adjuntar el sustento PDF a continuación
        return ResponseEntity.ok(java.util.Map.of(
                "mensaje", "Asistencia registrada manualmente con auditoría inmutable exitosamente!",
                "id", asistencia.getId()));
    }

    private static final long MAX_SUSTENTO_BYTES = 5L * 1024 * 1024;

    @org.springframework.beans.factory.annotation.Value("${archivos.dir:./archivos}")
    private String archivosDir;

    // Adjunta (o reemplaza) el sustento PDF de una asistencia: máximo 5 MB
    @PostMapping(value = "/{id}/sustento", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> subirSustento(@PathVariable Long id,
                                           @RequestParam("archivo") org.springframework.web.multipart.MultipartFile archivo,
                                           Authentication authentication) {
        Asistencia asistencia = asistenciaRepository.findById(id).orElse(null);
        if (asistencia == null) {
            return ResponseEntity.notFound().build();
        }
        Usuario supervisor = usuarioRepository.findByUsername(authentication.getName()).orElse(null);
        if (supervisor == null) {
            return ResponseEntity.status(403).body("Usuario no autorizado");
        }
        if (archivo == null || archivo.isEmpty()) {
            return ResponseEntity.badRequest().body("Seleccione un archivo PDF.");
        }
        if (archivo.getSize() > MAX_SUSTENTO_BYTES) {
            return ResponseEntity.badRequest().body("El archivo supera el máximo de 5 MB.");
        }
        try {
            byte[] bytes = archivo.getBytes();
            // Se revisa el contenido real (firma %PDF), no solo la extensión
            if (bytes.length < 5 || !new String(bytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")) {
                return ResponseEntity.badRequest().body("Solo se aceptan archivos PDF.");
            }
            java.nio.file.Path carpeta = java.nio.file.Paths.get(archivosDir, "sustentos").toAbsolutePath().normalize();
            java.nio.file.Files.createDirectories(carpeta);
            String nombreInterno = java.util.UUID.randomUUID() + ".pdf";
            java.nio.file.Files.write(carpeta.resolve(nombreInterno), bytes);

            String anterior = asistencia.getSustentoNombre();
            String nombreOriginal = archivo.getOriginalFilename() == null ? "sustento.pdf"
                    : java.nio.file.Paths.get(archivo.getOriginalFilename()).getFileName().toString();
            if (nombreOriginal.length() > 200) nombreOriginal = nombreOriginal.substring(nombreOriginal.length() - 200);
            asistencia.setSustentoArchivo(nombreInterno);
            asistencia.setSustentoNombre(nombreOriginal);
            asistenciaRepository.save(asistencia);

            AuditoriaAsistencia auditoria = new AuditoriaAsistencia();
            auditoria.setAsistencia(asistencia);
            auditoria.setSupervisorResponsable(supervisor);
            auditoria.setFechaModificacion(LocalDateTime.now());
            auditoria.setCampoModificado("sustentoPdf");
            auditoria.setValorAnterior(anterior != null ? anterior : "null");
            auditoria.setValorNuevo(nombreOriginal);
            auditoria.setMotivoCambio("Adjunto de sustento PDF");
            auditoriaRepository.save(auditoria);

            // El archivo reemplazado no se borra del disco: la auditoría puede necesitarlo
            return ResponseEntity.ok("Sustento adjuntado correctamente.");
        } catch (java.io.IOException e) {
            return ResponseEntity.internalServerError().body("No se pudo guardar el archivo en el servidor.");
        }
    }

    @GetMapping("/{id}/sustento")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> descargarSustento(@PathVariable Long id) {
        Asistencia asistencia = asistenciaRepository.findById(id).orElse(null);
        if (asistencia == null || asistencia.getSustentoArchivo() == null) {
            return ResponseEntity.notFound().build();
        }
        java.nio.file.Path carpeta = java.nio.file.Paths.get(archivosDir, "sustentos").toAbsolutePath().normalize();
        java.nio.file.Path ruta = carpeta.resolve(asistencia.getSustentoArchivo()).normalize();
        if (!ruta.startsWith(carpeta) || !java.nio.file.Files.exists(ruta)) {
            return ResponseEntity.notFound().build();
        }
        try {
            org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
            headers.setContentType(org.springframework.http.MediaType.APPLICATION_PDF);
            headers.setContentDisposition(org.springframework.http.ContentDisposition.inline()
                    .filename(asistencia.getSustentoNombre() != null ? asistencia.getSustentoNombre() : "sustento.pdf",
                            java.nio.charset.StandardCharsets.UTF_8).build());
            return ResponseEntity.ok().headers(headers).body(java.nio.file.Files.readAllBytes(ruta));
        } catch (java.io.IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @PutMapping("/{id}")
    @Transactional // la asistencia y su auditoría se guardan juntas o no se guarda ninguna
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> modificarAsistenciaManual(@PathVariable Long id, 
                                                       @RequestBody AsistenciaUpdateRequest req,
                                                       Authentication authentication) {
        
        if (req.getMotivoCambio() == null || req.getMotivoCambio().trim().isEmpty()) {
            return ResponseEntity.badRequest().body("El motivo de cambio es obligatorio para modificaciones manuales.");
        }

        Optional<Asistencia> asistenciaOpt = asistenciaRepository.findById(id);
        if (asistenciaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        String username = authentication.getName();
        Usuario supervisor = usuarioRepository.findByUsername(username).orElse(null);

        if (supervisor == null) {
            return ResponseEntity.status(403).body("Usuario no autorizado");
        }

        Asistencia asistencia = asistenciaOpt.get();
        boolean modificado = false;
        
        // Helper para chequear y registrar auditoría
        modificado = registrarAuditoriaSiCambio(asistencia, supervisor, "horaEntrada", 
            asistencia.getHoraEntrada() != null ? asistencia.getHoraEntrada().toString() : "null",
            req.getHoraEntrada() != null ? req.getHoraEntrada().toString() : "null", req.getMotivoCambio()) || modificado;
            
        modificado = registrarAuditoriaSiCambio(asistencia, supervisor, "horaSalida", 
            asistencia.getHoraSalida() != null ? asistencia.getHoraSalida().toString() : "null",
            req.getHoraSalida() != null ? req.getHoraSalida().toString() : "null", req.getMotivoCambio()) || modificado;
            
        modificado = registrarAuditoriaSiCambio(asistencia, supervisor, "estado", 
            asistencia.getEstado() != null ? asistencia.getEstado() : "null",
            req.getEstado() != null ? req.getEstado() : "null", req.getMotivoCambio()) || modificado;

        String tipoNuevo = "JUSTIFICADO".equalsIgnoreCase(req.getEstado()) ? normalizarTipo(req.getTipoAusencia()) : null;
        modificado = registrarAuditoriaSiCambio(asistencia, supervisor, "tipoAusencia",
            asistencia.getTipoAusencia(), tipoNuevo, req.getMotivoCambio()) || modificado;

        String observacionNueva = textoOpcional(req.getObservacion());
        modificado = registrarAuditoriaSiCambio(asistencia, supervisor, "observacion",
            asistencia.getObservacion(), observacionNueva, req.getMotivoCambio()) || modificado;

        if (modificado) {
            asistencia.setHoraEntrada(req.getHoraEntrada());
            asistencia.setHoraSalida(req.getHoraSalida());
            asistencia.setEstado(req.getEstado());
            asistencia.setTipoAusencia(tipoNuevo);
            asistencia.setObservacion(observacionNueva);
            asistencia.setMotivoJustificacion(req.getMotivoCambio());
            asistenciaRepository.save(asistencia);
            return ResponseEntity.ok("Asistencia modificada correctamente con registro de auditoría.");
        } else {
            return ResponseEntity.ok("No se detectaron cambios en la asistencia.");
        }
    }

    // Registra vacaciones, descanso médico, licencias, etc. para un rango de días: esos días quedan
    // JUSTIFICADOS con su código de tareo y el sistema ya no los cuenta como falta.
    @PostMapping("/ausencias")
    @Transactional
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> registrarAusencia(@jakarta.validation.Valid @RequestBody com.asistencia.backend.payload.request.AusenciaRangoRequest req,
                                               Authentication authentication) {
        String tipo = normalizarTipo(req.getTipoAusencia());
        if (tipo == null) {
            return ResponseEntity.badRequest().body("Tipo de ausencia no válido. Use: " + String.join(", ", TIPOS_AUSENCIA));
        }
        if (req.getHasta().isBefore(req.getDesde())) {
            return ResponseEntity.badRequest().body("La fecha de fin no puede ser anterior a la de inicio.");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(req.getDesde(), req.getHasta()) > 366) {
            return ResponseEntity.badRequest().body("El rango no puede superar un año.");
        }
        Usuario supervisor = usuarioRepository.findByUsername(authentication.getName()).orElse(null);
        if (supervisor == null) {
            return ResponseEntity.status(403).body("Supervisor no autenticado");
        }
        Usuario usuario = usuarioRepository.findById(req.getUsuarioId()).orElse(null);
        if (usuario == null) {
            return ResponseEntity.badRequest().body("Usuario no encontrado con ID: " + req.getUsuarioId());
        }

        int registrados = 0;
        List<String> omitidos = new java.util.ArrayList<>();
        for (java.time.LocalDate dia = req.getDesde(); !dia.isAfter(req.getHasta()); dia = dia.plusDays(1)) {
            Optional<Asistencia> existente = asistenciaRepository.findByUsuarioAndFecha(usuario, dia);
            // Si ese día ya marcó entrada, trabajó: no se pisa su marcación
            if (existente.isPresent() && existente.get().getHoraEntrada() != null) {
                omitidos.add(dia.toString());
                continue;
            }
            Asistencia a = existente.orElseGet(Asistencia::new);
            String valorAnt = existente.map(x -> "Estado: " + x.getEstado() + ", Tipo: " + x.getTipoAusencia()).orElse("NO_EXISTIA");
            a.setUsuario(usuario);
            a.setFecha(dia);
            a.setHoraEntrada(null);
            a.setHoraSalida(null);
            a.setEstado("JUSTIFICADO");
            a.setTipoAusencia(tipo);
            a.setMotivoJustificacion(req.getMotivo().trim());
            a.setObservacion(textoOpcional(req.getObservacion()));
            asistenciaRepository.save(a);

            AuditoriaAsistencia auditoria = new AuditoriaAsistencia();
            auditoria.setAsistencia(a);
            auditoria.setSupervisorResponsable(supervisor);
            auditoria.setFechaModificacion(LocalDateTime.now());
            auditoria.setCampoModificado("AUSENCIA_" + tipo);
            auditoria.setValorAnterior(valorAnt);
            auditoria.setValorNuevo("Estado: JUSTIFICADO, Tipo: " + tipo);
            auditoria.setMotivoCambio(req.getMotivo().trim());
            auditoriaRepository.save(auditoria);
            registrados++;
        }

        String mensaje = "Ausencia registrada en " + registrados + " día(s).";
        if (!omitidos.isEmpty()) {
            mensaje += " Se omitieron " + omitidos.size() + " día(s) con marcación de entrada: " + String.join(", ", omitidos) + ".";
        }
        return ResponseEntity.ok(mensaje);
    }

    private static final List<String> TIPOS_AUSENCIA = List.of("V", "CITT", "DM", "LS", "F");

    // Devuelve el código de ausencia válido en mayúsculas, o null si viene vacío o no es reconocido
    private String normalizarTipo(String tipo) {
        if (tipo == null) return null;
        String t = tipo.trim().toUpperCase();
        return TIPOS_AUSENCIA.contains(t) ? t : null;
    }

    private String textoOpcional(String texto) {
        if (texto == null || texto.trim().isEmpty()) return null;
        String t = texto.trim();
        return t.length() > 500 ? t.substring(0, 500) : t;
    }

    private boolean registrarAuditoriaSiCambio(Asistencia asistencia, Usuario supervisor, String campo, String valorAnt, String valorNue, String motivo) {
        if (valorAnt == null) valorAnt = "null";
        if (valorNue == null) valorNue = "null";
        
        if (!valorAnt.equals(valorNue)) {
            AuditoriaAsistencia auditoria = new AuditoriaAsistencia();
            auditoria.setAsistencia(asistencia);
            auditoria.setSupervisorResponsable(supervisor);
            auditoria.setFechaModificacion(LocalDateTime.now());
            auditoria.setCampoModificado(campo);
            auditoria.setValorAnterior(valorAnt);
            auditoria.setValorNuevo(valorNue);
            auditoria.setMotivoCambio(motivo);
            auditoriaRepository.save(auditoria);
            return true;
        }
        return false;
    }
}
