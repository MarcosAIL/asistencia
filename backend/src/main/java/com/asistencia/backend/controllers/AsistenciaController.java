package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.AuditoriaAsistencia;
import com.asistencia.backend.payload.request.AsistenciaManualCreateRequest;
import com.asistencia.backend.payload.request.AsistenciaUpdateRequest;
import com.asistencia.backend.payload.request.AusenciaRangoRequest;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.AuditoriaAsistenciaRepository;
import com.asistencia.backend.services.AsistenciaManualService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/asistencias")
@PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
public class AsistenciaController {

    private final AsistenciaManualService servicio;
    private final AsistenciaRepository asistenciaRepository;
    private final AuditoriaAsistenciaRepository auditoriaRepository;

    public AsistenciaController(AsistenciaManualService servicio, AsistenciaRepository asistenciaRepository,
                                AuditoriaAsistenciaRepository auditoriaRepository) {
        this.servicio = servicio;
        this.asistenciaRepository = asistenciaRepository;
        this.auditoriaRepository = auditoriaRepository;
    }

    // Listado paginado y filtrado en el servidor (sin fechas: últimos 30 días)
    @GetMapping
    public Map<String, Object> buscar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String texto,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamano) {
        Page<Asistencia> page = servicio.buscar(desde, hasta, estado, texto, pagina, tamano);
        return Map.of(
                "contenido", page.getContent(),
                "total", page.getTotalElements(),
                "pagina", page.getNumber(),
                "tamano", page.getSize(),
                "totalPaginas", page.getTotalPages());
    }

    // Las 500 modificaciones más recientes (la tabla completa puede crecer sin límite)
    @GetMapping("/auditoria")
    public List<AuditoriaAsistencia> getAuditoria() {
        return auditoriaRepository.findTop500ByOrderByFechaModificacionDesc();
    }

    @GetMapping("/{id}/auditoria")
    public List<AuditoriaAsistencia> getAuditoriaByAsistencia(@PathVariable Long id) {
        return auditoriaRepository.findByAsistenciaIdOrderByFechaModificacionDesc(id);
    }

    // Se devuelve el id para que el frontend pueda adjuntar el sustento PDF a continuación
    @PostMapping
    public Map<String, Object> crear(@Valid @RequestBody AsistenciaManualCreateRequest req, Authentication auth) {
        Asistencia asistencia = servicio.crear(req, auth.getName());
        return Map.of("mensaje", "Asistencia registrada manualmente con auditoría inmutable exitosamente!",
                "id", asistencia.getId());
    }

    @PutMapping("/{id}")
    public String modificar(@PathVariable Long id, @RequestBody AsistenciaUpdateRequest req, Authentication auth) {
        return servicio.modificar(id, req, auth.getName());
    }

    // Vacaciones, descanso médico, licencias, etc. para un rango de fechas
    @PostMapping("/ausencias")
    public String registrarAusencia(@Valid @RequestBody AusenciaRangoRequest req, Authentication auth) {
        return servicio.registrarAusencia(req, auth.getName());
    }

    @PostMapping(value = "/{id}/sustento", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String subirSustento(@PathVariable Long id, @RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        servicio.adjuntarSustento(id, archivo, auth.getName());
        return "Sustento adjuntado correctamente.";
    }

    @GetMapping("/{id}/sustento")
    public ResponseEntity<byte[]> descargarSustento(@PathVariable Long id) throws IOException {
        Optional<Asistencia> asistencia = asistenciaRepository.findById(id);
        Optional<Path> ruta = asistencia.flatMap(servicio::rutaSustento);
        if (ruta.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        String nombre = asistencia.get().getSustentoNombre() != null ? asistencia.get().getSustentoNombre() : "sustento.pdf";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline().filename(nombre, StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(Files.readAllBytes(ruta.get()));
    }
}
