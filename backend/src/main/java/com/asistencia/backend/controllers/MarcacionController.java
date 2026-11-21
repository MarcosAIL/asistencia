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
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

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

    // Marcación sin internet: el QR escaneado se acepta hasta N días después, con la hora del propio QR
    @Value("${marcacion.sin-conexion.max-dias:7}")
    private int maxDiasSinConexion;
    // Diferencia tolerada entre la hora del QR y la hora en que el celular dice haberlo escaneado
    private static final long DESFASE_TOLERADO_MS = 3 * 60_000;
    // Dos marcaciones con menos de esta diferencia son el mismo envío repetido (respuesta perdida por mala señal)
    private static final long MISMO_ENVIO_MS = 2 * 60_000;
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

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

    private static String hmacHex(String clave, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException("Error calculando HMAC para QR dinámico", e);
        }
    }

    // Clave propia de cada sede, derivada del secreto del servidor. El kiosco la guarda para generar
    // el QR sin internet; si se filtra, solo sirve para esa sede y nunca revela el secreto general.
    private String claveKiosco(long sedeId) {
        return hmacHex(qrSecret, "kiosco:" + sedeId);
    }

    private String firmarQr(long sedeId, long timestamp) {
        return hmacHex(claveKiosco(sedeId), sedeId + ":" + timestamp);
    }

    // Instante (ms) en que el kiosco generó el QR, o null si el token está adulterado o mal formado.
    // Los tokens de prueba (solo en local) no traen hora: se toma la actual.
    private Long instanteDelToken(String token) {
        if (token == null || token.isBlank()) return null;
        // Tokens estáticos de prueba, solo si se habilitan explícitamente en la configuración
        if (token.equals("VALID_QR_CODE") || token.startsWith("SEDE_")) {
            return permitirTokensPrueba ? System.currentTimeMillis() : null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
            String[] parts = raw.split(":");
            if (parts.length != 3) return null;
            long sedeId = Long.parseLong(parts[0]);
            long timestamp = Long.parseLong(parts[1]);
            return firmarQr(sedeId, timestamp).equals(parts[2]) ? timestamp : null;
        } catch (Exception e) {
            return null;
        }
    }

    // En línea el QR caduca a los 75 s (con 5 s de tolerancia por desfase horario).
    // Sin conexión se acepta hasta N días después, porque el celular lo envía cuando recupera la señal.
    private boolean tokenVigente(long instanteQr, long ahoraMs, boolean sinConexion) {
        long ageMs = ahoraMs - instanteQr;
        long maximo = sinConexion ? Duration.ofDays(maxDiasSinConexion).toMillis() : 75_000;
        return ageMs >= -5000 && ageMs <= maximo;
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
        String rawToken = sId + ":" + timestamp + ":" + firmarQr(sId, timestamp);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(rawToken.getBytes(StandardCharsets.UTF_8));

        Map<String, Object> response = new HashMap<>();
        response.put("token", token);
        response.put("sedeId", sId);
        response.put("timestamp", timestamp);
        response.put("expiresInSeconds", 60);
        return ResponseEntity.ok(response);
    }

    // Hora del servidor (pública): el kiosco corrige con ella su reloj cada vez que tiene internet
    @GetMapping("/hora")
    public Map<String, Long> horaServidor() {
        return Map.of("horaServidor", System.currentTimeMillis());
    }

    // Activa un equipo como kiosco de la sede: le entrega la clave con la que genera el QR sin internet.
    // También devuelve la hora del servidor para avisar si el reloj del equipo está desfasado.
    @GetMapping("/kiosco/clave")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> obtenerClaveKiosco(@RequestParam Long sedeId) {
        Map<String, Object> response = new HashMap<>();
        response.put("sedeId", sedeId);
        response.put("clave", claveKiosco(sedeId));
        response.put("horaServidor", System.currentTimeMillis());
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

        // 0. Validar Token QR Dinámico Antifraude (RF11): firma y vigencia.
        // Va primero porque, sin conexión, la hora de la marcación es la que trae el QR firmado.
        boolean sinConexion = Boolean.TRUE.equals(request.getSinConexion());
        long ahoraMs = System.currentTimeMillis();
        Long instanteQr = instanteDelToken(request.getQrToken());
        if (instanteQr == null || !tokenVigente(instanteQr, ahoraMs, sinConexion)) {
            registrarIncidencia(usuario, "QR_INVALIDO", sinConexion
                    ? "Marcación sin conexión con un código QR inválido, adulterado o de hace más de " + maxDiasSinConexion + " días."
                    : "Intento de marcación con código QR inválido, adulterado o expirado.");
            return ResponseEntity.badRequest().body(sinConexion
                    ? "El código QR guardado sin conexión no es válido o tiene más de " + maxDiasSinConexion + " días."
                    : "Código QR inválido o expirado. Escanee el código dinámico rotativo actualizado.");
        }

        LocalDateTime ahoraDT = sinConexion
                ? LocalDateTime.ofInstant(Instant.ofEpochMilli(instanteQr), ZoneId.systemDefault())
                : LocalDateTime.now();
        LocalDate hoy = ahoraDT.toLocalDate();
        LocalTime ahora = ahoraDT.toLocalTime();

        // 1. Identificar el turno de la marcación (puede haber varios turnos el mismo día, y un
        // turno nocturno de ayer que sigue en curso: RF12)
        AsignacionTurno asignacion;
        Asistencia asistencia;
        if (tipo.equals("ENTRADA")) {
            asignacion = turnoParaEntrada(usuario, ahoraDT);
            asistencia = asignacion == null ? null : asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asignacion).orElse(null);
        } else {
            asistencia = asistenciaParaSalida(usuario, ahoraDT);
            asignacion = asistencia != null ? turnoDeAsistencia(usuario, asistencia) : null;
            if (asignacion == null) {
                List<AsignacionTurno> deHoy = asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(usuario, hoy);
                asignacion = deHoy.isEmpty() ? null : deHoy.get(0);
            }
        }
        if (asignacion == null) {
            registrarIncidencia(usuario, "SIN_TURNO", "Intento de marcación sin turno asignado para el día.");
            return ResponseEntity.badRequest().body(sinConexion
                    ? "No tenías un turno asignado el día de esta marcación (" + ahoraDT.format(FORMATO_HORA) + ")."
                    : "No tienes un turno asignado para hoy.");
        }
        Turno turno = asignacion.getTurno();
        LocalDate fechaAsistencia = asignacion.getFecha();

        // 2. Un mismo trabajador no puede usar dos veces el mismo QR.
        // Sin conexión no aplica: el celular puede reenviar la misma marcación si perdió la respuesta,
        // y el reuso se detecta con la asistencia guardada (la salida debe ser posterior a la entrada).
        qrUsados.values().removeIf(caduca -> caduca < ahoraMs);
        String claveQr = usuario.getId() + ":" + request.getQrToken();
        boolean esTokenPrueba = request.getQrToken().equals("VALID_QR_CODE") || request.getQrToken().startsWith("SEDE_");
        if (!esTokenPrueba && !sinConexion && qrUsados.containsKey(claveQr)) {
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
            asistencia = new Asistencia();
            asistencia.setUsuario(usuario);
            asistencia.setFecha(fechaAsistencia);
            asistencia.setAsignacion(asignacion);
        }

        boolean reemplazaFaltaAutomatica = false;
        if (tipo.equals("ENTRADA")) {
            if (asistencia.getHoraEntrada() != null) {
                if (sinConexion && esMismoEnvio(momentoEntrada(asistencia, turno), ahoraDT)) {
                    return ResponseEntity.ok("Tu marcación de ENTRADA sin conexión ya estaba registrada.");
                }
                return ResponseEntity.badRequest().body("Ya tienes registrada una marcación de entrada para este turno.");
            }
            // Una entrada sin conexión puede llegar después de que el sistema registró la falta automática
            reemplazaFaltaAutomatica = "FALTA".equals(asistencia.getEstado());
            if (reemplazaFaltaAutomatica) asistencia.setMotivoJustificacion(null);
            asistencia.setHoraEntrada(ahora);
            asistencia.setEntradaSinConexion(sinConexion);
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
                if (sinConexion && esMismoEnvio(momentoSalida(asistencia, turno), ahoraDT)) {
                    return ResponseEntity.ok("Tu marcación de SALIDA sin conexión ya estaba registrada.");
                }
                return ResponseEntity.badRequest().body("Ya tienes registrada tu marcación de salida para este turno.");
            }
            // Sin conexión, el QR de la salida no puede ser el mismo ni uno anterior al de la entrada
            if (!ahoraDT.isAfter(momentoEntrada(asistencia, turno))) {
                registrarIncidencia(usuario, "QR_REUTILIZADO", "Salida marcada con un código QR igual o anterior al de su entrada ("
                        + ahoraDT.format(FORMATO_HORA) + ").");
                return ResponseEntity.badRequest().body("La salida usa el mismo código QR de tu entrada o uno anterior. Escanea el código actual del kiosco.");
            }
            asistencia.setHoraSalida(ahora);
            asistencia.setSalidaSinConexion(sinConexion);
            asistencia.setLatitudSalida(request.getLatitud());
            asistencia.setLongitudSalida(request.getLongitud());
        }

        try {
            asistenciaRepository.saveAndFlush(asistencia);
        } catch (DataIntegrityViolationException e) {
            // Doble envío simultáneo: la restricción única por turno (asignacion_id) evita la asistencia duplicada
            return ResponseEntity.badRequest().body("Tu marcación ya fue registrada. Actualiza la pantalla para verla.");
        }
        // Solo una marcación exitosa consume el QR; un intento rechazado (ej. sin GPS) permite reintentar con el mismo código
        if (!esTokenPrueba) {
            qrUsados.put(claveQr, ahoraMs + VIGENCIA_REGISTRO_QR_MS);
        }

        if (sinConexion) {
            revisarMarcacionSinConexion(usuario, tipo, ahoraDT, request, ahoraMs, reemplazaFaltaAutomatica);
        }
        String registrada = sinConexion
                ? "Marcación de " + tipo + " sin conexión (" + ahoraDT.format(FORMATO_HORA) + ") registrada"
                : "Marcación de " + tipo + " registrada";

        // Salida antes del fin del turno: se registra, pero queda una incidencia para que el supervisor la revise
        LocalDateTime finDelTurno = finTurno(fechaAsistencia, turno);
        if (tipo.equals("SALIDA") && ahoraDT.isBefore(finDelTurno)) {
            long minutosAntes = Duration.between(ahoraDT, finDelTurno).toMinutes();
            registrarIncidencia(usuario, "SALIDA_ANTICIPADA", "Salida marcada " + minutosAntes
                    + " min antes del fin del turno (" + finDelTurno.toLocalTime().withNano(0) + ").");
            return ResponseEntity.ok(registrada + ". Saliste antes del fin de tu turno: tu supervisor revisará la incidencia.");
        }
        return ResponseEntity.ok(registrada + " exitosamente.");
    }

    /**
     * Turno para una ENTRADA: el primero (de ayer o de hoy) cuya ventana está abierta (desde 30 min antes del
     * inicio hasta el fin) y que aún no tiene entrada. Si no hay ninguno, se devuelve el turno que explica el
     * rechazo: uno ya marcado y en curso ("ya tienes entrada"), el próximo de hoy ("muy temprano") o el último
     * de hoy ("tu turno ya finalizó"). Null si no tiene turnos.
     */
    private AsignacionTurno turnoParaEntrada(Usuario usuario, LocalDateTime ahoraDT) {
        LocalDate hoy = ahoraDT.toLocalDate();
        List<AsignacionTurno> deAyer = asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(usuario, hoy.minusDays(1));
        List<AsignacionTurno> deHoy = asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(usuario, hoy);
        List<AsignacionTurno> candidatos = new ArrayList<>(deAyer);
        candidatos.addAll(deHoy);

        AsignacionTurno marcadoEnCurso = null;
        for (AsignacionTurno c : candidatos) {
            boolean enVentana = !ahoraDT.isBefore(inicioTurno(c.getFecha(), c.getTurno()).minusMinutes(30))
                    && !ahoraDT.isAfter(finTurno(c.getFecha(), c.getTurno()));
            if (!enVentana) continue;
            boolean conEntrada = asistenciaRepository.findFirstByAsignacionOrderByIdAsc(c)
                    .map(a -> a.getHoraEntrada() != null).orElse(false);
            if (!conEntrada) return c;
            marcadoEnCurso = c;
        }
        if (marcadoEnCurso != null) return marcadoEnCurso;
        for (AsignacionTurno c : deHoy) {
            if (ahoraDT.isBefore(inicioTurno(c.getFecha(), c.getTurno()).minusMinutes(30))) return c;
        }
        return deHoy.isEmpty() ? null : deHoy.get(deHoy.size() - 1);
    }

    /**
     * Asistencia que se cierra con una SALIDA: la entrada abierta más reciente de hoy o, al amanecer, la de un
     * turno nocturno de ayer. Si no hay ninguna abierta, la última ya cerrada de hoy (para responder
     * "ya registraste tu salida"). Null si hoy no marcó nada.
     */
    private Asistencia asistenciaParaSalida(Usuario usuario, LocalDateTime ahoraDT) {
        LocalDate hoy = ahoraDT.toLocalDate();
        List<Asistencia> deHoy = asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(usuario, hoy);
        for (int k = deHoy.size() - 1; k >= 0; k--) {
            Asistencia a = deHoy.get(k);
            if (a.getHoraEntrada() != null && a.getHoraSalida() == null) return a;
        }
        for (Asistencia a : asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(usuario, hoy.minusDays(1))) {
            if (a.getHoraEntrada() == null || a.getHoraSalida() != null) continue;
            AsignacionTurno t = turnoDeAsistencia(usuario, a);
            if (t != null && esNocturno(t.getTurno())) return a;
        }
        for (int k = deHoy.size() - 1; k >= 0; k--) {
            if (deHoy.get(k).getHoraEntrada() != null) return deHoy.get(k);
        }
        return null;
    }

    // Turno de una asistencia; las anteriores a los turnos múltiples no lo guardan y se usa el del día
    private AsignacionTurno turnoDeAsistencia(Usuario usuario, Asistencia a) {
        if (a.getAsignacion() != null) return a.getAsignacion();
        List<AsignacionTurno> delDia = asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(usuario, a.getFecha());
        return delDia.isEmpty() ? null : delDia.get(0);
    }

    // Incidencias propias de una marcación enviada después de hacerse sin internet
    private void revisarMarcacionSinConexion(Usuario usuario, String tipo, LocalDateTime momentoQr, MarcacionRequest request,
                                             long ahoraMs, boolean reemplazaFaltaAutomatica) {
        // El reloj del celular puede estar adelantado o atrasado: se corrige con la hora en que envió la marcación
        if (request.getHoraEscaneo() != null && request.getHoraEnvio() != null) {
            long escaneoCorregido = request.getHoraEscaneo() + (ahoraMs - request.getHoraEnvio());
            long instanteQr = momentoQr.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            long desfase = Math.abs(escaneoCorregido - instanteQr);
            if (desfase > DESFASE_TOLERADO_MS) {
                LocalDateTime escaneo = LocalDateTime.ofInstant(Instant.ofEpochMilli(escaneoCorregido), ZoneId.systemDefault());
                registrarIncidencia(usuario, "SIN_CONEXION_DESFASE", "La " + tipo + " sin conexión usó un QR generado el "
                        + momentoQr.format(FORMATO_HORA) + ", pero el celular lo escaneó cerca del " + escaneo.format(FORMATO_HORA)
                        + " (" + Duration.ofMillis(desfase).toMinutes() + " min de diferencia). Revisa si se usó una foto del código.");
            }
        }
        if (reemplazaFaltaAutomatica) {
            registrarIncidencia(usuario, "SINCRONIZACION_TARDIA", "La entrada sin conexión del " + momentoQr.format(FORMATO_HORA)
                    + " llegó después de que el sistema registró la falta automática. La falta se reemplazó por la marcación.");
        }
    }

    private boolean esMismoEnvio(LocalDateTime registrada, LocalDateTime recibida) {
        return Math.abs(Duration.between(registrada, recibida).toMillis()) <= MISMO_ENVIO_MS;
    }

    // Fecha y hora completas de la entrada: si es anterior a la ventana del turno, ocurrió pasada la medianoche
    private LocalDateTime momentoEntrada(Asistencia asistencia, Turno turno) {
        LocalDateTime entrada = LocalDateTime.of(asistencia.getFecha(), asistencia.getHoraEntrada());
        return entrada.isBefore(inicioTurno(asistencia.getFecha(), turno).minusMinutes(30)) ? entrada.plusDays(1) : entrada;
    }

    private LocalDateTime momentoSalida(Asistencia asistencia, Turno turno) {
        LocalDateTime salida = LocalDateTime.of(asistencia.getFecha(), asistencia.getHoraSalida());
        return salida.isBefore(momentoEntrada(asistencia, turno)) ? salida.plusDays(1) : salida;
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
