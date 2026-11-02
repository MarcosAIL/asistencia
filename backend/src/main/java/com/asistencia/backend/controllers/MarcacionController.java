package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.MarcacionRequest;
import com.asistencia.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/marcacion")
public class MarcacionController {

    // Secreto HMAC del QR dinámico, configurable en application.properties (RF11)
    @Value("${qr.secret}")
    private String qrSecret;

    // Solo para pruebas locales: acepta tokens estáticos (VALID_QR_CODE, SEDE_*). Debe ser false en producción.
    @Value("${qr.permitir-tokens-prueba:false}")
    private boolean permitirTokensPrueba;

    // QR ya usados por cada trabajador ("usuarioId:token" -> instante en que caduca el registro).
    // El QR del kiosco es compartido, pero un mismo trabajador no puede usar dos veces el mismo código.
    // Basta con memoria: el token deja de ser válido a los 75 s, así que tras un reinicio no hay nada que recordar.
    private final Map<String, Long> qrUsados = new ConcurrentHashMap<>();
    private static final long VIGENCIA_REGISTRO_QR_MS = 80_000;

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
            SecretKeySpec key = new SecretKeySpec(qrSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(key);
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("Error calculando HMAC para QR dinámico", e);
        }
    }

    private boolean validarTokenQR(String token) {
        if (token == null || token.isBlank()) return false;
        // Tokens estáticos de prueba, solo si se habilitan explícitamente en la configuración
        if (token.equals("VALID_QR_CODE") || token.startsWith("SEDE_")) return permitirTokensPrueba;
        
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
            return ageMs >= -5000 && ageMs <= 75000;
        } catch (Exception e) {
            return false;
        }
    }

    // Sede codificada en el QR (token dinámico "sedeId:timestamp:firma" o token de prueba "SEDE_<id>").
    // Solo el token de prueba VALID_QR_CODE devuelve null; un QR genérico (sedeId=0) no coincide con ninguna sede.
    private Long sedeDelToken(String token) {
        try {
            if (token.equals("VALID_QR_CODE")) return null;
            if (token.startsWith("SEDE_")) return Long.parseLong(token.substring(5));
            String raw = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
            return Long.parseLong(raw.split(":")[0]);
        } catch (Exception e) {
            return 0L;
        }
    }

    // RF11: Endpoint para generar token dinámico rotativo
    // Solo el kiosco/supervisor muestra el QR; un operario no debe poder generarse su propio código
    @GetMapping("/qr-dinamico")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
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

        String tipo = request.getTipo() != null ? request.getTipo().trim().toUpperCase() : "";
        if (!tipo.equals("ENTRADA") && !tipo.equals("SALIDA")) {
            return ResponseEntity.badRequest().body("Tipo de marcación inválido.");
        }

        LocalDate hoy = LocalDate.now();
        LocalTime ahora = LocalTime.now();
        LocalDateTime ahoraDT = LocalDateTime.of(hoy, ahora);

        // 1. Identificar Asignación de Turno y fecha de asistencia (con soporte nocturno RF12)
        AsignacionTurno asignacion = null;
        Turno turno = null;
        Asistencia asistencia = null;
        LocalDate fechaAsistencia = hoy;

        if (tipo.equals("ENTRADA")) {
            // RF12: entrada pasada la medianoche para un turno nocturno que comenzó ayer (llegada tarde)
            AsignacionTurno asigHoy = asignacionRepository.findByUsuarioAndFecha(usuario, hoy).orElse(null);
            boolean turnoDeHoyEnVentana = asigHoy != null
                    && !ahoraDT.isBefore(inicioTurno(hoy, asigHoy.getTurno()).minusMinutes(30));
            if (!turnoDeHoyEnVentana) {
                LocalDate ayer = hoy.minusDays(1);
                Optional<AsignacionTurno> asigAyerOpt = asignacionRepository.findByUsuarioAndFecha(usuario, ayer);
                if (asigAyerOpt.isPresent() && esNocturno(asigAyerOpt.get().getTurno())
                        && ahoraDT.isBefore(finTurno(ayer, asigAyerOpt.get().getTurno()))) {
                    Optional<Asistencia> asistAyerOpt = asistenciaRepository.findByUsuarioAndFecha(usuario, ayer);
                    if (asistAyerOpt.isEmpty() || asistAyerOpt.get().getHoraEntrada() == null) {
                        asignacion = asigAyerOpt.get();
                        turno = asignacion.getTurno();
                        fechaAsistencia = ayer;
                        asistencia = asistAyerOpt.orElse(null);
                    }
                }
            }
        }

        if (tipo.equals("SALIDA")) {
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
                    if (esNocturno(tAyer)) {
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

        // 2. Validar Token QR Dinámico Antifraude (RF11): firma y vigencia
        if (!validarTokenQR(request.getQrToken())) {
            registrarIncidencia(usuario, "QR_INVALIDO", "Intento de marcación con código QR inválido, adulterado o expirado.");
            return ResponseEntity.badRequest().body("Código QR inválido o expirado. Escanee el código dinámico rotativo actualizado.");
        }
        long ahoraMs = System.currentTimeMillis();
        qrUsados.values().removeIf(caduca -> caduca < ahoraMs);
        String claveQr = usuario.getId() + ":" + request.getQrToken();
        boolean esTokenPrueba = request.getQrToken().equals("VALID_QR_CODE") || request.getQrToken().startsWith("SEDE_");
        if (!esTokenPrueba && qrUsados.containsKey(claveQr)) {
            registrarIncidencia(usuario, "QR_REUTILIZADO", "Intento de marcación reutilizando un código QR que el trabajador ya había usado.");
            return ResponseEntity.badRequest().body("Este código QR ya fue usado. Escanea el código actualizado del kiosco.");
        }

        // 3. Validar Área asignada: el QR escaneado debe ser de la sede del área donde le toca laborar
        // Prioridad: sede/área de reemplazo de la asignación del día; si no, las áreas fijas del trabajador.
        List<Area> areasPermitidas = new ArrayList<>();
        if (asignacion.getAreaOverride() != null) {
            areasPermitidas.add(asignacion.getAreaOverride());
        } else if (usuario.getAreas() != null) {
            areasPermitidas.addAll(usuario.getAreas());
        }
        Sede sedeOverride = asignacion.getSedeOverride();
        if (sedeOverride != null) {
            areasPermitidas.removeIf(a -> !a.getSede().getId().equals(sedeOverride.getId()));
        }

        if (areasPermitidas.isEmpty() && sedeOverride == null) {
            registrarIncidencia(usuario, "SIN_AREA", "Intento de marcación sin área asignada. El trabajador no puede marcar hasta que se le asigne un área.");
            return ResponseEntity.badRequest().body("No tienes un área asignada. Comunícate con tu supervisor para que te asigne una.");
        }

        Long sedeQrId = sedeDelToken(request.getQrToken());
        Sede sede;
        Area area;
        if (sedeQrId == null) {
            // Token de prueba sin sede (solo en local): se toma la primera área permitida
            area = areasPermitidas.isEmpty() ? null : areasPermitidas.get(0);
            sede = sedeOverride != null ? sedeOverride : area.getSede();
        } else {
            area = areasPermitidas.stream()
                    .filter(a -> a.getSede().getId().equals(sedeQrId))
                    .findFirst().orElse(null);
            sede = sedeOverride != null ? sedeOverride : (area != null ? area.getSede() : null);
            if (sede == null || !sede.getId().equals(sedeQrId)) {
                String asignadas = sedeOverride != null ? sedeOverride.getNombre()
                        : areasPermitidas.stream().map(a -> a.getNombre() + " (" + a.getSede().getNombre() + ")")
                                .distinct().reduce((x, y) -> x + ", " + y).orElse("-");
                registrarIncidencia(usuario, "AREA_NO_ASIGNADA", "Intento de marcación con el QR de la sede ID " + sedeQrId
                        + ", que no corresponde a su área asignada: " + asignadas + ".");
                return ResponseEntity.badRequest().body("Este código QR no corresponde a tu área asignada (" + asignadas + "). Marca en el kiosco de tu sede.");
            }
        }

        // 4. Validar Rango de Tiempo (RF12)
        // Se puede marcar desde 30 mins antes del inicio hasta el fin del turno (fechas completas, soporta cruce de medianoche).
        if (tipo.equals("ENTRADA")) {
            if (ahoraDT.isBefore(inicioTurno(fechaAsistencia, turno).minusMinutes(30))) {
                registrarIncidencia(usuario, "MARCACION_ANTICIPADA", "Intento de entrada anticipada antes del rango permitido (-30 min).");
                return ResponseEntity.badRequest().body("Aún es muy temprano para marcar tu entrada (máximo 30 min antes).");
            }
            if (ahoraDT.isAfter(finTurno(fechaAsistencia, turno))) {
                registrarIncidencia(usuario, "MARCACION_FUERA_DE_TURNO", "Intento de marcar entrada después de finalizado el turno.");
                return ResponseEntity.badRequest().body("Tu turno de hoy ya finalizó. Solicita a tu supervisor el registro manual.");
            }
        }

        // 5. Validar Geolocalización Haversine (RF13)
        // Validación estricta: una sede sin coordenadas no permite marcar, para no aceptar marcaciones sin geocerca
        if (sede == null || sede.getLatitud() == null || sede.getLongitud() == null) {
            String nombreSede = sede != null ? sede.getNombre() : "-";
            registrarIncidencia(usuario, "SEDE_SIN_GEOCERCA", "Intento de marcación en la sede " + nombreSede
                    + ", que no tiene latitud y longitud configuradas.");
            return ResponseEntity.badRequest().body("Tu sede aún no tiene su ubicación configurada. Comunícate con tu supervisor.");
        }
        if (request.getLatitud() == null || request.getLongitud() == null) {
            registrarIncidencia(usuario, "SIN_UBICACION", "Intento de marcación sin coordenadas GPS en una sede con geocerca.");
            return ResponseEntity.badRequest().body("No se recibió tu ubicación GPS. Activa el GPS y vuelve a intentarlo.");
        }
        double radio = sede.getRadioPermitido() != null ? sede.getRadioPermitido() : 100.0;
        double distancia = calculateDistance(request.getLatitud(), request.getLongitud(), sede.getLatitud(), sede.getLongitud());

        if (distancia > radio) {
            registrarIncidencia(usuario, "FUERA_DE_RANGO", String.format(Locale.US, "Marcación fuera del perímetro de la sede (%s). Distancia: %.1fm (Radio permitido: %.1fm)", sede.getNombre(), distancia, radio));
            return ResponseEntity.badRequest().body(String.format(Locale.US, "Estás fuera del perímetro permitido de la sede (Distancia: %.0f metros, Máximo: %.0f m).", distancia, radio));
        }

        // 6. Registrar o actualizar Asistencia
        if (asistencia == null) {
            asistencia = asistenciaRepository.findByUsuarioAndFecha(usuario, fechaAsistencia).orElse(new Asistencia());
            asistencia.setUsuario(usuario);
            asistencia.setFecha(fechaAsistencia);
        }

        if (tipo.equals("ENTRADA")) {
            if (asistencia.getHoraEntrada() != null) {
                return ResponseEntity.badRequest().body("Ya tienes registrada una marcación de entrada para este turno.");
            }
            asistencia.setHoraEntrada(ahora);
            asistencia.setSede(sede);
            asistencia.setArea(area);
            asistencia.setLatitudEntrada(request.getLatitud());
            asistencia.setLongitudEntrada(request.getLongitud());
            
            // Determinar puntualidad o tardanza
            if (ahoraDT.isAfter(inicioTurno(fechaAsistencia, turno))) {
                asistencia.setEstado("TARDANZA");
            } else {
                asistencia.setEstado("PUNTUAL");
            }
        } else {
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
        }

        try {
            asistenciaRepository.saveAndFlush(asistencia);
        } catch (DataIntegrityViolationException e) {
            // Doble envío simultáneo: la restricción única (usuario, fecha) evita la asistencia duplicada
            return ResponseEntity.badRequest().body("Tu marcación ya fue registrada. Actualiza la pantalla para verla.");
        }
        // Solo una marcación exitosa consume el QR; un intento rechazado (ej. sin GPS) permite reintentar con el mismo código
        if (!esTokenPrueba) {
            qrUsados.put(claveQr, ahoraMs + VIGENCIA_REGISTRO_QR_MS);
        }

        // Salida antes del fin del turno: se registra, pero queda una incidencia para que el supervisor la revise
        LocalDateTime finDelTurno = finTurno(fechaAsistencia, turno);
        if (tipo.equals("SALIDA") && ahoraDT.isBefore(finDelTurno)) {
            long minutosAntes = Duration.between(ahoraDT, finDelTurno).toMinutes();
            registrarIncidencia(usuario, "SALIDA_ANTICIPADA", "Salida marcada " + minutosAntes
                    + " min antes del fin del turno (" + finDelTurno.toLocalTime().withNano(0) + ").");
            return ResponseEntity.ok("Marcación de SALIDA registrada. Saliste antes del fin de tu turno: tu supervisor revisará la incidencia.");
        }
        return ResponseEntity.ok("Marcación de " + tipo + " registrada exitosamente.");
    }

    private boolean esNocturno(Turno t) {
        return Boolean.TRUE.equals(t.getEsNocturno()) || t.cruzaMedianoche();
    }

    private LocalDateTime inicioTurno(LocalDate fecha, Turno t) {
        return LocalDateTime.of(fecha, t.getHoraInicio());
    }

    // Si la hora de fin es menor a la de inicio, el turno termina al día siguiente
    private LocalDateTime finTurno(LocalDate fecha, Turno t) {
        return inicioTurno(fecha, t).plusMinutes(t.duracionMinutos());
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
