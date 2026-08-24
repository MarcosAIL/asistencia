package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.MarcacionRequest;
import com.asistencia.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/marcacion")
public class MarcacionController {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AsignacionTurnoRepository asignacionRepository;

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    // Fórmula de Haversine para calcular distancia en metros
    private double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371000; // Radio de la tierra en metros
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    @PostMapping
    public ResponseEntity<?> registrarMarcacion(@RequestBody MarcacionRequest request, Authentication authentication) {
        String username = authentication.getName();
        Optional<Usuario> usuarioOpt = usuarioRepository.findByUsername(username);
        if (usuarioOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Usuario no encontrado.");
        }
        Usuario usuario = usuarioOpt.get();

        // 1. Validar Token QR (Simulado por ahora)
        if (request.getQrToken() == null || request.getQrToken().isEmpty()) {
            registrarIncidencia(usuario, "QR_INVALIDO", "Intento de marcación con QR inválido o vacío.");
            return ResponseEntity.badRequest().body("Token QR inválido.");
        }

        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();

        // 2. Buscar Turno Asignado para hoy
        Optional<AsignacionTurno> asignacionOpt = asignacionRepository.findByUsuarioAndFecha(usuario, hoy);
        if (asignacionOpt.isEmpty()) {
            registrarIncidencia(usuario, "SIN_TURNO", "Intento de marcación sin turno asignado para el día.");
            return ResponseEntity.badRequest().body("No tienes un turno asignado para hoy.");
        }

        AsignacionTurno asignacion = asignacionOpt.get();
        Turno turno = asignacion.getTurno();

        // 3. Validar Rango de Tiempo (RF12)
        // Se puede marcar hasta 30 mins antes de la entrada.
        if (request.getTipo().equalsIgnoreCase("ENTRADA")) {
            if (ahora.isBefore(turno.getHoraInicio().minusMinutes(30))) {
                registrarIncidencia(usuario, "MARCACION_ANTICIPADA", "Intento de entrada muy temprano.");
                return ResponseEntity.badRequest().body("Aún es muy temprano para marcar tu entrada.");
            }
        }

        // 4. Validar Geolocalización (RF13)
        // Buscar Sede (de la asignación o default)
        Sede sede = asignacion.getSedeOverride();
        if (sede == null && asignacion.getAreaOverride() != null) {
            sede = asignacion.getAreaOverride().getSede();
        }
        
        if (sede != null && sede.getLatitud() != null && sede.getLongitud() != null) {
            double radio = sede.getRadioPermitido() != null ? sede.getRadioPermitido() : 100.0;
            double distancia = calculateDistance(request.getLatitud(), request.getLongitud(), sede.getLatitud(), sede.getLongitud());
            
            if (distancia > radio) {
                registrarIncidencia(usuario, "FUERA_DE_RANGO", "Marcación fuera del perímetro de la sede. Distancia: " + distancia + "m");
                return ResponseEntity.badRequest().body("Estás fuera del rango permitido de tu sede.");
            }
        } else {
            // Si la sede no tiene GPS configurado, lo pasamos o lo bloqueamos. Por ahora lo permitimos con una advertencia.
            // idealmente deberíamos bloquear, pero para pruebas es mejor permitir.
        }

        // 5. Registrar Asistencia
        Asistencia asistencia = asistenciaRepository.findByUsuarioAndFecha(usuario, hoy).orElse(new Asistencia());
        asistencia.setUsuario(usuario);
        asistencia.setFecha(hoy);

        if (request.getTipo().equalsIgnoreCase("ENTRADA")) {
            if (asistencia.getHoraEntrada() != null) {
                return ResponseEntity.badRequest().body("Ya tienes registrada una entrada para hoy.");
            }
            asistencia.setHoraEntrada(ahora);
            asistencia.setLatitudEntrada(request.getLatitud());
            asistencia.setLongitudEntrada(request.getLongitud());
            
            // Determinar estado de entrada
            if (ahora.isAfter(turno.getHoraInicio())) {
                asistencia.setEstado("TARDANZA");
            } else {
                asistencia.setEstado("PUNTUAL");
            }
        } else if (request.getTipo().equalsIgnoreCase("SALIDA")) {
            if (asistencia.getHoraEntrada() == null) {
                registrarIncidencia(usuario, "SALIDA_SIN_ENTRADA", "Intento de salida sin haber marcado entrada.");
                return ResponseEntity.badRequest().body("No puedes marcar salida sin haber marcado entrada.");
            }
            if (asistencia.getHoraSalida() != null) {
                return ResponseEntity.badRequest().body("Ya tienes registrada una salida para hoy.");
            }
            asistencia.setHoraSalida(ahora);
            asistencia.setLatitudSalida(request.getLatitud());
            asistencia.setLongitudSalida(request.getLongitud());
            
            // Si ya era tardanza, mantenemos tardanza u otro cálculo, pero simplifiquemos
        } else {
            return ResponseEntity.badRequest().body("Tipo de marcación inválido.");
        }

        asistenciaRepository.save(asistencia);
        return ResponseEntity.ok("Marcación de " + request.getTipo() + " registrada exitosamente.");
    }

    private void registrarIncidencia(Usuario usuario, String tipo, String descripcion) {
        Incidencia incidencia = new Incidencia();
        incidencia.setUsuario(usuario);
        incidencia.setFechaReporte(LocalDateTime.now());
        incidencia.setTipo(tipo);
        incidencia.setDescripcion(descripcion);
        incidenciaRepository.save(incidencia);
    }
}
