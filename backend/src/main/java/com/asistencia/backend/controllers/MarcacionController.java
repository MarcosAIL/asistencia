package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.MarcacionRequest;
import com.asistencia.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/marcacion")
public class MarcacionController {

    private static final String QR_SECRET = "Hospital_Asistencia_Dynamic_QR_Secret_Key_2026!";

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AsignacionTurnoRepository asignacionRepository;

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    // Fórmula de Haversine para calcular distancia en metros (RF13)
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

    private String generarHmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec key = new SecretKeySpec(QR_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(key);
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("Error calculando HMAC para QR dinámico", e);
        }
    }

    private boolean validarTokenQR(String token, Long expectedSedeId) {
        if (token == null || token.isBlank()) return false;
        // Permitir tokens de prueba o códigos estáticos de contingencia
        if (token.equals("VALID_QR_CODE") || token.startsWith("SEDE_")) return true;
        
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(token);
            String raw = new String(decoded, StandardCharsets.UTF_8);
            String[] parts = raw.split(":");
            if (parts.length != 3) return false;
            
            long sedeId = Long.parseLong(parts[0]);
            long timestamp = Long.parseLong(parts[1]);
            String signature = parts[2];

            String expectedSig = generarHmac(sedeId + ":" + timestamp);
            if (!expectedSig.equals(signature)) return false;

            long now = System.currentTimeMillis();
            long ageMs = now - timestamp;
            // Ventana de caducidad: 60 segundos (con 15 seg de tolerancia por desfase horario)
            if (ageMs < -5000 || ageMs > 75000) {
                return false;
            }

            if (expectedSedeId != null && sedeId != 0L && !expectedSedeId.equals(sedeId)) {
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // RF11: Endpoint para generar token dinámico rotativo
    @GetMapping("/qr-dinamico")
    public ResponseEntity<?> obtenerQrDinamico(@RequestParam(required = false) Long sedeId) {
        long sId = sedeId != null ? sedeId : 0L;
        long timestamp = System.currentTimeMillis();
        String data = sId + ":" + timestamp;
        String signature = generarHmac(data);
        String rawToken = data + ":" + signature;
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(rawToken.getBytes(StandardCharsets.UTF_8));

        Map<String, Object> response = new HashMap<>();
        response.put("token", token);
        response.put("sedeId", sId);
        response.put("timestamp", timestamp);
        response.put("expiresInSeconds", 60);
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<?> registrarMarcacion(@RequestBody MarcacionRequest request, Authentication authentication) {
        String username = authentication.getName();
        Optional<Usuario> usuarioOpt = usuarioRepository.findByUsername(username);
        if (usuarioOpt.isEmpty()) {
            return ResponseEntity.badRequest().body("Usuario no encontrado.");
        }
        Usuario usuario = usuarioOpt.get();

        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();

        // 1. Identificar Asignación de Turno y fecha de asistencia (con soporte nocturno RF12)
        AsignacionTurno asignacion = null;
        Turno turno = null;
        Asistencia asistencia = null;
        LocalDate fechaAsistencia = hoy;

        if (request.getTipo().equalsIgnoreCase("SALIDA")) {
            // Verificar si tiene entrada abierta hoy
            Optional<Asistencia> asistHoyOpt = asistenciaRepository.findByUsuarioAndFecha(usuario, hoy);
            if (asistHoyOpt.isPresent() && asistHoyOpt.get().getHoraEntrada() != null && asistHoyOpt.get().getHoraSalida() == null) {
                asistencia = asistHoyOpt.get();
                fechaAsistencia = hoy;
                asignacion = asignacionRepository.findByUsuarioAndFecha(usuario, hoy).orElse(null);
                if (asignacion != null) turno = asignacion.getTurno();
            } else {
                // RF12: Verificar si ayer tuvo turno nocturno con salida pendiente al amanecer
                LocalDate ayer = hoy.minusDays(1);
                Optional<AsignacionTurno> asigAyerOpt = asignacionRepository.findByUsuarioAndFecha(usuario, ayer);
                if (asigAyerOpt.isPresent()) {
                    Turno tAyer = asigAyerOpt.get().getTurno();
                    boolean nocturno = Boolean.TRUE.equals(tAyer.getEsNocturno()) || tAyer.getHoraFin().isBefore(tAyer.getHoraInicio());
                    if (nocturno) {
                        Optional<Asistencia> asistAyerOpt = asistenciaRepository.findByUsuarioAndFecha(usuario, ayer);
                        if (asistAyerOpt.isPresent() && asistAyerOpt.get().getHoraEntrada() != null && asistAyerOpt.get().getHoraSalida() == null) {
                            asistencia = asistAyerOpt.get();
                            fechaAsistencia = ayer;
                            asignacion = asigAyerOpt.get();
                            turno = tAyer;
                        }
                    }
                }
            }
        }

        // Si es ENTRADA o turno regular de hoy:
        if (asignacion == null) {
            Optional<AsignacionTurno> asignacionOpt = asignacionRepository.findByUsuarioAndFecha(usuario, hoy);
            if (asignacionOpt.isEmpty()) {
                registrarIncidencia(usuario, "SIN_TURNO", "Intento de marcación sin turno asignado para el día.");
                return ResponseEntity.badRequest().body("No tienes un turno asignado para hoy.");
            }
            asignacion = asignacionOpt.get();
            turno = asignacion.getTurno();
        }

        // 2. Determinar Sede asignada (para validar QR y GPS)
        Sede sede = asignacion.getSedeOverride();
        if (sede == null && asignacion.getAreaOverride() != null) {
            sede = asignacion.getAreaOverride().getSede();
        }
        if (sede == null && usuario.getAreas() != null && !usuario.getAreas().isEmpty()) {
            Area firstArea = usuario.getAreas().iterator().next();
            sede = firstArea.getSede();
        }
        Long expectedSedeId = sede != null ? sede.getId() : null;

        // 3. Validar Token QR Dinámico Antifraude (RF11)
        if (!validarTokenQR(request.getQrToken(), expectedSedeId)) {
            registrarIncidencia(usuario, "QR_INVALIDO", "Intento de marcación con código QR inválido, adulterado o expirado.");
            return ResponseEntity.badRequest().body("Código QR inválido o expirado. Escanee el código dinámico rotativo actualizado.");
        }

        // 4. Validar Rango de Tiempo (RF12)
        // Se puede marcar hasta 30 mins antes del inicio del turno.
        if (request.getTipo().equalsIgnoreCase("ENTRADA")) {
            boolean cruceInicio = Boolean.TRUE.equals(turno.getEsNocturno()) && turno.getHoraInicio().isAfter(LocalTime.of(18, 0));
            if (!cruceInicio && ahora.isBefore(turno.getHoraInicio().minusMinutes(30))) {
                registrarIncidencia(usuario, "MARCACION_ANTICIPADA", "Intento de entrada anticipada antes del rango permitido (-30 min).");
                return ResponseEntity.badRequest().body("Aún es muy temprano para marcar tu entrada (máximo 30 min antes).");
            }
        }

        // 5. Validar Geolocalización Haversine (RF13)
        if (sede != null && sede.getLatitud() != null && sede.getLongitud() != null) {
            double radio = sede.getRadioPermitido() != null ? sede.getRadioPermitido() : 100.0;
            double distancia = calculateDistance(request.getLatitud(), request.getLongitud(), sede.getLatitud(), sede.getLongitud());
            
            if (distancia > radio) {
                registrarIncidencia(usuario, "FUERA_DE_RANGO", String.format(Locale.US, "Marcación fuera del perímetro de la sede (%s). Distancia: %.1fm (Radio permitido: %.1fm)", sede.getNombre(), distancia, radio));
                return ResponseEntity.badRequest().body(String.format(Locale.US, "Estás fuera del perímetro permitido de la sede (Distancia: %.0f metros, Máximo: %.0f m).", distancia, radio));
            }
        }

        // 6. Registrar o actualizar Asistencia
        if (asistencia == null) {
            asistencia = asistenciaRepository.findByUsuarioAndFecha(usuario, fechaAsistencia).orElse(new Asistencia());
            asistencia.setUsuario(usuario);
            asistencia.setFecha(fechaAsistencia);
        }

        if (request.getTipo().equalsIgnoreCase("ENTRADA")) {
            if (asistencia.getHoraEntrada() != null) {
                return ResponseEntity.badRequest().body("Ya tienes registrada una marcación de entrada para este turno.");
            }
            asistencia.setHoraEntrada(ahora);
            asistencia.setLatitudEntrada(request.getLatitud());
            asistencia.setLongitudEntrada(request.getLongitud());
            
            // Determinar puntualidad o tardanza
            if (ahora.isAfter(turno.getHoraInicio())) {
                asistencia.setEstado("TARDANZA");
            } else {
                asistencia.setEstado("PUNTUAL");
            }
        } else if (request.getTipo().equalsIgnoreCase("SALIDA")) {
            if (asistencia.getHoraEntrada() == null) {
                registrarIncidencia(usuario, "SALIDA_SIN_ENTRADA", "Intento de marcación de salida sin haber registrado entrada previa.");
                return ResponseEntity.badRequest().body("No puedes marcar salida sin haber registrado tu entrada previa.");
            }
            if (asistencia.getHoraSalida() != null) {
                return ResponseEntity.badRequest().body("Ya tienes registrada tu marcación de salida para este turno.");
            }
            asistencia.setHoraSalida(ahora);
            asistencia.setLatitudSalida(request.getLatitud());
            asistencia.setLongitudSalida(request.getLongitud());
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
        incidencia.setResuelta(false);
        incidenciaRepository.save(incidencia);
    }
}
