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

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Marcación de asistencia.
 * - Con internet: el trabajador pulsa "Marcar asistencia" y se valida su ubicación GPS contra la geocerca
 *   de su sede (RF13). No se escanea nada.
 * - Sin internet: escanea con la cámara el QR impreso de su sede; el celular guarda la marcación y la envía
 *   al recuperar la señal. El QR se puede actualizar en cualquier momento y los impresos anteriores dejan de servir.
 */
@RestController
@RequestMapping("/api/marcacion")
public class MarcacionController {

    public static final String PREFIJO_QR = "ASIS";

    // Marcación sin internet: se acepta hasta N días después de escanear el QR
    @Value("${marcacion.sin-conexion.max-dias:3}")
    private int maxDiasSinConexion;
    // Ventana para detectar que en la sede sí había internet: otros marcaron en línea a esa misma hora
    private static final long VENTANA_CON_RED_MIN = 30;
    // Dos marcaciones con menos de esta diferencia son el mismo envío repetido (respuesta perdida por mala señal)
    private static final long MISMO_ENVIO_MS = 2 * 60_000;
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final SecureRandom ALEATORIO = new SecureRandom();

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AsignacionTurnoRepository asignacionRepository;

    @Autowired
    private AsistenciaRepository asistenciaRepository;

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    @Autowired
    private SedeRepository sedeRepository;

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

    // ---------- QR impreso de la sede (respaldo sin internet) ----------

    private static String nuevoCodigo() {
        byte[] bytes = new byte[18];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String contenidoQr(Sede sede) {
        return PREFIJO_QR + ":" + sede.getId() + ":" + sede.getCodigoQr();
    }

    private Map<String, Object> respuestaQr(Sede sede) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("sedeId", sede.getId());
        r.put("sede", sede.getNombre());
        r.put("contenido", contenidoQr(sede));
        r.put("actualizadoEn", sede.getQrActualizadoEn());
        return r;
    }

    // Ver el QR para imprimirlo (se crea la primera vez que se pide)
    @GetMapping("/qr-sede")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> verQrSede(@RequestParam Long sedeId) {
        Optional<Sede> sedeOpt = sedeRepository.findById(sedeId);
        if (sedeOpt.isEmpty()) return ResponseEntity.badRequest().body("Sede no encontrada.");
        Sede sede = sedeOpt.get();
        if (sede.getCodigoQr() == null) {
            sede.setCodigoQr(nuevoCodigo());
            sede.setQrActualizadoEn(LocalDateTime.now());
            sedeRepository.save(sede);
        }
        return ResponseEntity.ok(respuestaQr(sede));
    }

    // Actualizar el QR: los impresos anteriores (y sus fotos) dejan de servir para marcar
    @PostMapping("/qr-sede/actualizar")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> actualizarQrSede(@RequestParam Long sedeId) {
        Optional<Sede> sedeOpt = sedeRepository.findById(sedeId);
        if (sedeOpt.isEmpty()) return ResponseEntity.badRequest().body("Sede no encontrada.");
        Sede sede = sedeOpt.get();
        sede.setCodigoQrAnterior(sede.getCodigoQr());
        sede.setCodigoQr(nuevoCodigo());
        sede.setQrActualizadoEn(LocalDateTime.now());
        sedeRepository.save(sede);
        return ResponseEntity.ok(respuestaQr(sede));
    }

    /**
     * Sede del QR impreso, o null si el contenido no es válido. El código anterior solo vale para
     * marcaciones escaneadas antes de que se actualizara (el celular pudo guardarla sin internet).
     */
    private Sede sedeDelQr(String contenido, LocalDateTime momentoEscaneo) {
        if (contenido == null) return null;
        String[] partes = contenido.trim().split(":");
        if (partes.length != 3 || !PREFIJO_QR.equals(partes[0])) return null;
        long sedeId;
        try {
            sedeId = Long.parseLong(partes[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        Sede sede = sedeRepository.findById(sedeId).orElse(null);
        if (sede == null || sede.getCodigoQr() == null) return null;
        if (partes[2].equals(sede.getCodigoQr())) return sede;
        boolean anteriorVigente = partes[2].equals(sede.getCodigoQrAnterior())
                && sede.getQrActualizadoEn() != null && momentoEscaneo.isBefore(sede.getQrActualizadoEn());
        return anteriorVigente ? sede : null;
    }

    // Hora del servidor (pública)
    @GetMapping("/hora")
    public Map<String, Long> horaServidor() {
        return Map.of("horaServidor", System.currentTimeMillis());
    }

    // ---------- Marcación ----------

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

        // 0. Momento de la marcación. Con internet es la hora del servidor. Sin internet es la hora en que
        // el celular escaneó el QR impreso, corregida con la diferencia entre su reloj y el del servidor.
        boolean sinConexion = Boolean.TRUE.equals(request.getSinConexion());
        long ahoraMs = System.currentTimeMillis();
        LocalDateTime ahoraDT;
        if (sinConexion) {
            if (request.getHoraEscaneo() == null || request.getHoraEnvio() == null || request.getQrToken() == null) {
                registrarIncidencia(usuario, "QR_INVALIDO", "Marcación sin conexión incompleta (sin QR u horas del celular).");
                return ResponseEntity.badRequest().body("La marcación guardada sin conexión está incompleta. Márcala de nuevo.");
            }
            long escaneoMs = request.getHoraEscaneo() + (ahoraMs - request.getHoraEnvio());
            if (escaneoMs > ahoraMs + 60_000 || ahoraMs - escaneoMs > Duration.ofDays(maxDiasSinConexion).toMillis()) {
                registrarIncidencia(usuario, "SIN_CONEXION_VENCIDA", "Marcación sin conexión enviada más de "
                        + maxDiasSinConexion + " días después de hacerse, o con una hora imposible.");
                return ResponseEntity.badRequest().body("La marcación guardada sin conexión tiene más de " + maxDiasSinConexion
                        + " días. Pide a tu supervisor el registro manual.");
            }
            ahoraDT = LocalDateTime.ofInstant(Instant.ofEpochMilli(escaneoMs), ZoneId.systemDefault());
        } else {
            ahoraDT = LocalDateTime.now();
        }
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

        // 2. Áreas y sedes donde le toca laborar.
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
        List<Sede> sedesPermitidas = new ArrayList<>();
        if (sedeOverride != null) {
            sedesPermitidas.add(sedeOverride);
        } else {
            for (Area a : areasPermitidas) {
                if (a.getSede() != null && sedesPermitidas.stream().noneMatch(s -> s.getId().equals(a.getSede().getId()))) {
                    sedesPermitidas.add(a.getSede());
                }
            }
        }
        String asignadas = sedesPermitidas.stream().map(Sede::getNombre).reduce((x, y) -> x + ", " + y).orElse("-");

        // 3. Sede de la marcación
        Sede sede;
        if (sinConexion) {
            // Sin internet: la del QR impreso, que debe estar vigente y ser de una de sus sedes
            Sede sedeQr = sedeDelQr(request.getQrToken(), ahoraDT);
            if (sedeQr == null) {
                registrarIncidencia(usuario, "QR_INVALIDO", "Marcación sin conexión con un QR inválido o reemplazado (ya no vigente).");
                return ResponseEntity.badRequest().body("El QR escaneado no es válido o fue reemplazado por uno nuevo. Pide a tu supervisor el registro manual.");
            }
            if (sedesPermitidas.stream().noneMatch(s -> s.getId().equals(sedeQr.getId()))) {
                registrarIncidencia(usuario, "AREA_NO_ASIGNADA", "Marcación sin conexión con el QR de la sede " + sedeQr.getNombre()
                        + ", que no corresponde a su sede asignada: " + asignadas + ".");
                return ResponseEntity.badRequest().body("El QR escaneado es de otra sede (" + sedeQr.getNombre() + "). Tu sede es: " + asignadas + ".");
            }
            sede = sedeQr;
        } else {
            // Con internet: la sede asignada más cercana a la ubicación del celular
            if (request.getLatitud() == null || request.getLongitud() == null) {
                registrarIncidencia(usuario, "SIN_UBICACION", "Intento de marcación sin coordenadas GPS.");
                return ResponseEntity.badRequest().body("No se recibió tu ubicación GPS. Activa el GPS y vuelve a intentarlo.");
            }
            sede = null;
            double menor = Double.MAX_VALUE;
            for (Sede s : sedesPermitidas) {
                if (s.getLatitud() == null || s.getLongitud() == null) continue;
                double d = calculateDistance(request.getLatitud(), request.getLongitud(), s.getLatitud(), s.getLongitud());
                if (d < menor) {
                    menor = d;
                    sede = s;
                }
            }
            if (sede == null) {
                registrarIncidencia(usuario, "SEDE_SIN_GEOCERCA", "Intento de marcación en la sede " + asignadas
                        + ", que no tiene latitud y longitud configuradas.");
                return ResponseEntity.badRequest().body("Tu sede aún no tiene su ubicación configurada. Comunícate con tu supervisor.");
            }
        }
        final Long sedeId = sede.getId();
        Area area = areasPermitidas.stream().filter(a -> a.getSede().getId().equals(sedeId)).findFirst().orElse(null);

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

        // 5. Validar Geolocalización Haversine (RF13).
        // Sin internet el GPS del celular sigue funcionando: si mandó su ubicación, también debe estar en la sede.
        boolean conUbicacion = request.getLatitud() != null && request.getLongitud() != null;
        if (sede.getLatitud() == null || sede.getLongitud() == null) {
            if (!sinConexion) {
                registrarIncidencia(usuario, "SEDE_SIN_GEOCERCA", "Intento de marcación en la sede " + sede.getNombre()
                        + ", que no tiene latitud y longitud configuradas.");
                return ResponseEntity.badRequest().body("Tu sede aún no tiene su ubicación configurada. Comunícate con tu supervisor.");
            }
        } else if (conUbicacion) {
            double radio = sede.getRadioPermitido() != null ? sede.getRadioPermitido() : 100.0;
            double distancia = calculateDistance(request.getLatitud(), request.getLongitud(), sede.getLatitud(), sede.getLongitud());
            if (distancia > radio) {
                registrarIncidencia(usuario, "FUERA_DE_RANGO", String.format(Locale.US, "Marcación%s fuera del perímetro de la sede (%s). Distancia: %.1fm (Radio permitido: %.1fm)",
                        sinConexion ? " sin conexión" : "", sede.getNombre(), distancia, radio));
                return ResponseEntity.badRequest().body(String.format(Locale.US, "Estás fuera del perímetro permitido de la sede (Distancia: %.0f metros, Máximo: %.0f m).", distancia, radio));
            }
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
            // Sin conexión, la salida no puede ser anterior ni igual a la entrada
            if (!ahoraDT.isAfter(momentoEntrada(asistencia, turno))) {
                registrarIncidencia(usuario, "SALIDA_ANTES_DE_ENTRADA", "Salida sin conexión con hora igual o anterior a su entrada ("
                        + ahoraDT.format(FORMATO_HORA) + ").");
                return ResponseEntity.badRequest().body("La salida guardada es anterior a tu entrada. Pide a tu supervisor el registro manual.");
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

        if (sinConexion) {
            revisarMarcacionSinConexion(usuario, tipo, ahoraDT, sede, conUbicacion, reemplazaFaltaAutomatica);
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

    /**
     * Alertas para el supervisor sobre una marcación hecha sin internet:
     * - sin ubicación GPS: no se pudo comprobar que estuviera en la sede;
     * - otros trabajadores de la misma sede marcaron con internet a esa hora: en la sede sí había señal,
     *   así que pudo marcar desde otro lugar con una foto del QR impreso;
     * - llegó después de la falta automática.
     */
    private void revisarMarcacionSinConexion(Usuario usuario, String tipo, LocalDateTime momento, Sede sede,
                                             boolean conUbicacion, boolean reemplazaFaltaAutomatica) {
        if (!conUbicacion) {
            registrarIncidencia(usuario, "SIN_CONEXION_SIN_GPS", "La " + tipo + " sin conexión del " + momento.format(FORMATO_HORA)
                    + " en " + sede.getNombre() + " se hizo sin ubicación GPS: no se pudo comprobar que estuviera en la sede.");
        }
        long otrosEnLinea = asistenciaRepository.findByFecha(momento.toLocalDate()).stream()
                .filter(a -> a.getSede() != null && sede.getId().equals(a.getSede().getId()))
                .filter(a -> a.getUsuario() != null && !usuario.getId().equals(a.getUsuario().getId()))
                .filter(a -> marcoEnLineaCerca(a.getHoraEntrada(), a.getEntradaSinConexion(), momento)
                        || marcoEnLineaCerca(a.getHoraSalida(), a.getSalidaSinConexion(), momento))
                .count();
        if (otrosEnLinea > 0) {
            registrarIncidencia(usuario, "SIN_CONEXION_CON_RED", "La " + tipo + " sin conexión del " + momento.format(FORMATO_HORA)
                    + " usó el QR impreso de " + sede.getNombre() + ", pero " + otrosEnLinea
                    + " compañero(s) marcaron con internet en esa sede a esa hora. Revisa si marcó desde otro lugar con una foto del QR.");
        }
        if (reemplazaFaltaAutomatica) {
            registrarIncidencia(usuario, "SINCRONIZACION_TARDIA", "La entrada sin conexión del " + momento.format(FORMATO_HORA)
                    + " llegó después de que el sistema registró la falta automática. La falta se reemplazó por la marcación.");
        }
    }

    private boolean marcoEnLineaCerca(LocalTime hora, Boolean sinConexion, LocalDateTime momento) {
        if (hora == null || Boolean.TRUE.equals(sinConexion)) return false;
        long minutos = Math.abs(Duration.between(hora, momento.toLocalTime()).toMinutes());
        return minutos <= VENTANA_CON_RED_MIN;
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
