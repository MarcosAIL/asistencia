package com.asistencia.backend.services;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.AuditoriaAsistencia;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.payload.request.AsistenciaManualCreateRequest;
import com.asistencia.backend.payload.request.AsistenciaUpdateRequest;
import com.asistencia.backend.payload.request.AusenciaRangoRequest;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.AuditoriaAsistenciaRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Correcciones manuales de asistencia (RF17/RF18), ausencias por rango (vacaciones, licencias...) y
 * sustentos PDF. Todo cambio queda en la auditoría inmutable junto con el supervisor que lo hizo.
 */
@Service
public class AsistenciaManualService {

    public static final List<String> TIPOS_AUSENCIA = List.of("V", "CITT", "DM", "LS", "F");
    public static final long MAX_SUSTENTO_BYTES = 5L * 1024 * 1024;
    private static final int MAX_POR_PAGINA = 100;

    private final AsistenciaRepository asistenciaRepository;
    private final AsignacionTurnoRepository asignacionRepository;
    private final AuditoriaAsistenciaRepository auditoriaRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock reloj;
    private final Path carpetaSustentos;

    public AsistenciaManualService(AsistenciaRepository asistenciaRepository, AsignacionTurnoRepository asignacionRepository,
                                   AuditoriaAsistenciaRepository auditoriaRepository, UsuarioRepository usuarioRepository,
                                   Clock reloj, @Value("${archivos.dir:./archivos}") String archivosDir) {
        this.asistenciaRepository = asistenciaRepository;
        this.asignacionRepository = asignacionRepository;
        this.auditoriaRepository = auditoriaRepository;
        this.usuarioRepository = usuarioRepository;
        this.reloj = reloj;
        this.carpetaSustentos = Paths.get(archivosDir, "sustentos").toAbsolutePath().normalize();
    }

    // ------------------------------------------------------------------ Consulta paginada

    /** Página de asistencias filtrada en la base de datos. Sin fechas: los últimos 30 días. */
    @Transactional(readOnly = true)
    public Page<Asistencia> buscar(LocalDate desde, LocalDate hasta, String estado, String texto, int pagina, int tamano) {
        LocalDate fin = hasta != null ? hasta : LocalDate.now(reloj);
        LocalDate inicio = desde != null ? desde : fin.minusDays(30);
        if (inicio.isAfter(fin)) {
            throw new ReglaNegocioException("La fecha inicial no puede ser posterior a la final.");
        }
        String estadoFiltro = estado == null || estado.isBlank() ? null : estado.trim().toUpperCase();
        String textoFiltro = texto == null || texto.isBlank() ? null : "%" + texto.trim().toLowerCase() + "%";
        int size = Math.min(Math.max(tamano, 1), MAX_POR_PAGINA);
        return asistenciaRepository.buscar(inicio, fin, estadoFiltro, textoFiltro, PageRequest.of(Math.max(pagina, 0), size));
    }

    // ------------------------------------------------------------------ Alta manual (RF17)

    @Transactional
    public Asistencia crear(AsistenciaManualCreateRequest req, String supervisorUsername) {
        if (vacio(req.getMotivoJustificacion())) {
            throw new ReglaNegocioException("El motivo de justificación es mandatorio para registrar asistencia manual (RF17/RF18).");
        }
        Usuario supervisor = supervisor(supervisorUsername);
        Usuario usuario = usuarioRepository.findById(req.getUsuarioId())
                .orElseThrow(() -> new ReglaNegocioException("Usuario no encontrado con ID: " + req.getUsuarioId()));
        AsignacionTurno turno = turnoParaRegistroManual(usuario, req.getFecha(), req.getAsignacionId());

        // Si ese turno (o el día, si no tiene turno) ya tenía registro, se sobreescribe
        Optional<Asistencia> existente = turno != null
                ? asistenciaRepository.findFirstByAsignacionOrderByIdAsc(turno)
                : asistenciaRepository.findFirstByUsuarioAndFechaAndAsignacionIsNullOrderByIdAsc(usuario, req.getFecha());
        Asistencia asistencia = existente.orElseGet(Asistencia::new);
        String valorAnterior = existente.map(a -> "Estado: " + a.getEstado() + ", Entrada: " + a.getHoraEntrada()
                + ", Salida: " + a.getHoraSalida()).orElse("NO_EXISTIA");

        asistencia.setUsuario(usuario);
        asistencia.setFecha(req.getFecha());
        asistencia.setAsignacion(turno);
        asistencia.setHoraEntrada(req.getHoraEntrada());
        asistencia.setHoraSalida(req.getHoraSalida());
        asistencia.setEstado(req.getEstado());
        asistencia.setMotivoJustificacion(req.getMotivoJustificacion().trim());
        asistencia.setTipoAusencia("JUSTIFICADO".equalsIgnoreCase(req.getEstado()) ? normalizarTipo(req.getTipoAusencia()) : null);
        asistencia.setObservacion(textoOpcional(req.getObservacion()));
        asistenciaRepository.save(asistencia);

        auditar(asistencia, supervisor, existente.isPresent() ? "SOBREESCRITURA_MANUAL" : "CREACION_MANUAL", valorAnterior,
                "Estado: " + req.getEstado() + ", Entrada: " + req.getHoraEntrada() + ", Salida: " + req.getHoraSalida()
                        + (turno != null ? ", Turno: " + turno.getTurno().getNombre() : ""),
                req.getMotivoJustificacion().trim());
        return asistencia;
    }

    // Turno al que se liga un registro manual: el elegido, el único del día, o ninguno (registro de día completo)
    private AsignacionTurno turnoParaRegistroManual(Usuario usuario, LocalDate fecha, Long asignacionId) {
        List<AsignacionTurno> delDia = asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(usuario, fecha);
        if (asignacionId != null) {
            return delDia.stream().filter(a -> a.getId().equals(asignacionId)).findFirst()
                    .orElseThrow(() -> new ReglaNegocioException("El turno elegido no corresponde a ese trabajador y fecha."));
        }
        if (delDia.size() > 1) {
            throw new ReglaNegocioException("El trabajador tiene " + delDia.size() + " turnos el " + fecha
                    + ". Seleccione a cuál corresponde este registro.");
        }
        return delDia.isEmpty() ? null : delDia.get(0);
    }

    // ------------------------------------------------------------------ Corrección (RF17/RF18)

    @Transactional
    public String modificar(Long id, AsistenciaUpdateRequest req, String supervisorUsername) {
        if (vacio(req.getMotivoCambio())) {
            throw new ReglaNegocioException("El motivo de cambio es obligatorio para modificaciones manuales.");
        }
        Asistencia asistencia = asistenciaRepository.findById(id)
                .orElseThrow(() -> new ReglaNegocioException("Asistencia no encontrada."));
        Usuario supervisor = supervisor(supervisorUsername);
        String motivo = req.getMotivoCambio().trim();
        String tipoNuevo = "JUSTIFICADO".equalsIgnoreCase(req.getEstado()) ? normalizarTipo(req.getTipoAusencia()) : null;
        String observacionNueva = textoOpcional(req.getObservacion());

        boolean modificado = auditarSiCambia(asistencia, supervisor, "horaEntrada", asistencia.getHoraEntrada(), req.getHoraEntrada(), motivo);
        modificado |= auditarSiCambia(asistencia, supervisor, "horaSalida", asistencia.getHoraSalida(), req.getHoraSalida(), motivo);
        modificado |= auditarSiCambia(asistencia, supervisor, "estado", asistencia.getEstado(), req.getEstado(), motivo);
        modificado |= auditarSiCambia(asistencia, supervisor, "tipoAusencia", asistencia.getTipoAusencia(), tipoNuevo, motivo);
        modificado |= auditarSiCambia(asistencia, supervisor, "observacion", asistencia.getObservacion(), observacionNueva, motivo);
        if (!modificado) {
            return "No se detectaron cambios en la asistencia.";
        }
        asistencia.setHoraEntrada(req.getHoraEntrada());
        asistencia.setHoraSalida(req.getHoraSalida());
        asistencia.setEstado(req.getEstado());
        asistencia.setTipoAusencia(tipoNuevo);
        asistencia.setObservacion(observacionNueva);
        asistencia.setMotivoJustificacion(motivo);
        asistenciaRepository.save(asistencia);
        return "Asistencia modificada correctamente con registro de auditoría.";
    }

    // ------------------------------------------------------------------ Ausencias por rango

    /**
     * Vacaciones, descanso médico, licencias, etc. para un rango de días: cada día queda JUSTIFICADO con su
     * código y cubre todos los turnos de ese día. Los días en que el trabajador marcó entrada no se tocan.
     */
    @Transactional
    public String registrarAusencia(AusenciaRangoRequest req, String supervisorUsername) {
        String tipo = normalizarTipo(req.getTipoAusencia());
        if (tipo == null) {
            throw new ReglaNegocioException("Tipo de ausencia no válido. Use: " + String.join(", ", TIPOS_AUSENCIA));
        }
        if (req.getHasta().isBefore(req.getDesde())) {
            throw new ReglaNegocioException("La fecha de fin no puede ser anterior a la de inicio.");
        }
        if (ChronoUnit.DAYS.between(req.getDesde(), req.getHasta()) > 366) {
            throw new ReglaNegocioException("El rango no puede superar un año.");
        }
        Usuario supervisor = supervisor(supervisorUsername);
        Usuario usuario = usuarioRepository.findById(req.getUsuarioId())
                .orElseThrow(() -> new ReglaNegocioException("Usuario no encontrado con ID: " + req.getUsuarioId()));
        String motivo = req.getMotivo().trim();

        int registrados = 0;
        List<String> omitidos = new ArrayList<>();
        for (LocalDate dia = req.getDesde(); !dia.isAfter(req.getHasta()); dia = dia.plusDays(1)) {
            List<Asistencia> delDia = asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(usuario, dia);
            // Si ese día ya marcó entrada en algún turno, trabajó: no se pisa su marcación
            if (delDia.stream().anyMatch(a -> a.getHoraEntrada() != null)) {
                omitidos.add(dia.toString());
                continue;
            }
            // Las faltas automáticas de cada turno también pasan a justificadas; si no hay nada, registro de día completo
            List<Asistencia> aJustificar = delDia.isEmpty() ? List.of(nuevaDeDia(usuario, dia)) : delDia;
            for (Asistencia a : aJustificar) {
                String anterior = a.getId() == null ? "NO_EXISTIA" : "Estado: " + a.getEstado() + ", Tipo: " + a.getTipoAusencia();
                a.setHoraEntrada(null);
                a.setHoraSalida(null);
                a.setEstado("JUSTIFICADO");
                a.setTipoAusencia(tipo);
                a.setMotivoJustificacion(motivo);
                a.setObservacion(textoOpcional(req.getObservacion()));
                asistenciaRepository.save(a);
                auditar(a, supervisor, "AUSENCIA_" + tipo, anterior, "Estado: JUSTIFICADO, Tipo: " + tipo, motivo);
            }
            registrados++;
        }

        String mensaje = "Ausencia registrada en " + registrados + " día(s).";
        if (!omitidos.isEmpty()) {
            mensaje += " Se omitieron " + omitidos.size() + " día(s) con marcación de entrada: " + String.join(", ", omitidos) + ".";
        }
        return mensaje;
    }

    private Asistencia nuevaDeDia(Usuario usuario, LocalDate dia) {
        Asistencia a = new Asistencia();
        a.setUsuario(usuario);
        a.setFecha(dia);
        return a;
    }

    // ------------------------------------------------------------------ Sustento PDF

    /** Guarda (o reemplaza) el sustento PDF de una asistencia. Máximo 5 MB y contenido PDF real. */
    @Transactional
    public void adjuntarSustento(Long id, MultipartFile archivo, String supervisorUsername) {
        Asistencia asistencia = asistenciaRepository.findById(id)
                .orElseThrow(() -> new ReglaNegocioException("Asistencia no encontrada."));
        Usuario supervisor = supervisor(supervisorUsername);
        if (archivo == null || archivo.isEmpty()) {
            throw new ReglaNegocioException("Seleccione un archivo PDF.");
        }
        if (archivo.getSize() > MAX_SUSTENTO_BYTES) {
            throw new ReglaNegocioException("El archivo supera el máximo de 5 MB.");
        }
        try {
            byte[] bytes = archivo.getBytes();
            if (!esPdf(bytes)) {
                throw new ReglaNegocioException("Solo se aceptan archivos PDF.");
            }
            Files.createDirectories(carpetaSustentos);
            String nombreInterno = UUID.randomUUID() + ".pdf";
            Files.write(carpetaSustentos.resolve(nombreInterno), bytes);

            String anterior = asistencia.getSustentoNombre();
            String nombreOriginal = nombreSeguro(archivo.getOriginalFilename());
            asistencia.setSustentoArchivo(nombreInterno);
            asistencia.setSustentoNombre(nombreOriginal);
            asistenciaRepository.save(asistencia);
            // El archivo reemplazado no se borra del disco: la auditoría puede necesitarlo
            auditar(asistencia, supervisor, "sustentoPdf", anterior != null ? anterior : "null", nombreOriginal,
                    "Adjunto de sustento PDF");
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el archivo en el servidor.", e);
        }
    }

    /** Ruta del PDF de una asistencia, solo si existe y está dentro de la carpeta de sustentos. */
    public Optional<Path> rutaSustento(Asistencia asistencia) {
        if (asistencia.getSustentoArchivo() == null) return Optional.empty();
        Path ruta = carpetaSustentos.resolve(asistencia.getSustentoArchivo()).normalize();
        return ruta.startsWith(carpetaSustentos) && Files.exists(ruta) ? Optional.of(ruta) : Optional.empty();
    }

    // Se revisa el contenido real (firma %PDF-), no solo la extensión
    static boolean esPdf(byte[] bytes) {
        return bytes != null && bytes.length >= 5 && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-");
    }

    static String nombreSeguro(String original) {
        String nombre = original == null || original.isBlank() ? "sustento.pdf" : Paths.get(original).getFileName().toString();
        return nombre.length() > 200 ? nombre.substring(nombre.length() - 200) : nombre;
    }

    // ------------------------------------------------------------------ Utilidades

    private Usuario supervisor(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new ReglaNegocioException("Supervisor no autenticado."));
    }

    private boolean auditarSiCambia(Asistencia a, Usuario supervisor, String campo, Object antes, Object despues, String motivo) {
        String ant = antes == null ? "null" : antes.toString();
        String nue = despues == null ? "null" : despues.toString();
        if (Objects.equals(ant, nue)) return false;
        auditar(a, supervisor, campo, ant, nue, motivo);
        return true;
    }

    private void auditar(Asistencia a, Usuario supervisor, String campo, String antes, String despues, String motivo) {
        AuditoriaAsistencia auditoria = new AuditoriaAsistencia();
        auditoria.setAsistencia(a);
        auditoria.setSupervisorResponsable(supervisor);
        auditoria.setFechaModificacion(LocalDateTime.now(reloj));
        auditoria.setCampoModificado(campo);
        auditoria.setValorAnterior(antes);
        auditoria.setValorNuevo(despues);
        auditoria.setMotivoCambio(motivo);
        auditoriaRepository.save(auditoria);
    }

    /** Código de ausencia válido en mayúsculas, o null si viene vacío o no es reconocido. */
    public static String normalizarTipo(String tipo) {
        if (tipo == null) return null;
        String t = tipo.trim().toUpperCase();
        return TIPOS_AUSENCIA.contains(t) ? t : null;
    }

    static String textoOpcional(String texto) {
        if (texto == null || texto.trim().isEmpty()) return null;
        String t = texto.trim();
        return t.length() > 500 ? t.substring(0, 500) : t;
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }
}
