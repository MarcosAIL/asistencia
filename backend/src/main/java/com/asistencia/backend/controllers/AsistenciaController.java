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

        return ResponseEntity.ok("Asistencia registrada manualmente con auditoría inmutable exitosamente!");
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

        if (modificado) {
            asistencia.setHoraEntrada(req.getHoraEntrada());
            asistencia.setHoraSalida(req.getHoraSalida());
            asistencia.setEstado(req.getEstado());
            asistencia.setMotivoJustificacion(req.getMotivoCambio());
            asistenciaRepository.save(asistencia);
            return ResponseEntity.ok("Asistencia modificada correctamente con registro de auditoría.");
        } else {
            return ResponseEntity.ok("No se detectaron cambios en la asistencia.");
        }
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
