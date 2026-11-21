package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.response.ReporteDiarioDTO;
import com.asistencia.backend.payload.response.ReporteTareoDTO;
import com.asistencia.backend.reportes.ExportadorReportes;
import com.asistencia.backend.repository.AreaRepository;
import com.asistencia.backend.repository.SedeRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/reportes")
public class ReporteController {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private SedeRepository sedeRepository;

    @Autowired
    private AreaRepository areaRepository;

    @Autowired
    private com.asistencia.backend.repository.ObservacionTareoRepository observacionTareoRepository;

    @Autowired
    private com.asistencia.backend.services.ReporteService reporteService;

    @Autowired
    private com.asistencia.backend.services.FeriadoService feriadoService;

    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio",
            "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    // Calcular tareo de todos los usuarios para un mes específico con filtros opcionales (RF20, RF21)
    @GetMapping("/tareo")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<ReporteTareoDTO>> getTareoMensual(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        return ResponseEntity.ok(reporteService.tareoMensual(year, month, sedeId, areaId, usuarioId));
    }

    // RF21: Exportar a CSV (Excel compatible) con filtros y horas extras
    @GetMapping("/exportar/csv")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarCsv(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        
        // BOM UTF-8 para que Excel muestre bien las tildes y la ñ
        StringBuilder csvBuilder = new StringBuilder("\uFEFF");
        csvBuilder.append("DNI,Nombres,Apellidos,Dias Asignados,Dias Asistidos,Justificados,Faltas,Tardanzas,Minutos Tardanza,Horas Esperadas,Horas Reales,Horas Extras,Observaciones\n");

        if (datos != null) {
            for (ReporteTareoDTO d : datos) {
                csvBuilder.append(String.format(java.util.Locale.US, "%s,%s,%s,%d,%d,%d,%d,%d,%d,%.2f,%.2f,%.2f,%s\n",
                    csvCampo(d.getDni()), csvCampo(d.getNombres()), csvCampo(d.getApellidos()),
                    d.getDiasAsignados(), d.getDiasAsistidos(), d.getJustificados(), d.getFaltas(),
                    d.getTardanzas(), d.getTotalMinutosTardanza(),
                    d.getHorasEsperadas(), d.getHorasTrabajadasReal(), d.getHorasExtras(),
                    csvCampo(d.getObservacion())
                ));
            }
        }
        
        byte[] csvBytes = csvBuilder.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv; charset=UTF-8"));
        headers.setContentDispositionFormData("attachment", "tareo_" + year + "_" + month + ".csv");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        
        return ResponseEntity.ok().headers(headers).body(csvBytes);
    }

    // RF21: Tareo mensual en Excel (.xlsx) con valores numéricos reales
    @GetMapping("/exportar/excel")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarTareoExcel(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        byte[] archivo = ExportadorReportes.excel(tituloTareo(year, month), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_TAREO, filasTareo(datos));
        return descarga(archivo, XLSX, "tareo_" + year + "_" + month + ".xlsx");
    }

    // RF21: Tareo mensual en PDF
    @GetMapping("/exportar/pdf")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarTareoPdf(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        byte[] archivo = ExportadorReportes.pdf(tituloTareo(year, month), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_TAREO, filasTareo(datos));
        return descarga(archivo, MediaType.APPLICATION_PDF, "tareo_" + year + "_" + month + ".pdf");
    }

    // RF20: Reporte diario de asistencia (un registro por turno asignado en la fecha)
    @GetMapping("/diario")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<ReporteDiarioDTO>> getReporteDiario(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId) {
        return ResponseEntity.ok(reporteService.reporteDiario(fecha, sedeId, areaId));
    }

    @GetMapping("/diario/exportar/excel")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarDiarioExcel(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId) {
        byte[] archivo = ExportadorReportes.excel(tituloDiario(fecha), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_DIARIO, filasDiario(getReporteDiario(fecha, sedeId, areaId).getBody()));
        return descarga(archivo, XLSX, "reporte_diario_" + fecha + ".xlsx");
    }

    @GetMapping("/diario/exportar/pdf")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarDiarioPdf(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId) {
        byte[] archivo = ExportadorReportes.pdf(tituloDiario(fecha), descripcionFiltros(sedeId, areaId),
                ENCABEZADOS_DIARIO, filasDiario(getReporteDiario(fecha, sedeId, areaId).getBody()));
        return descarga(archivo, MediaType.APPLICATION_PDF, "reporte_diario_" + fecha + ".pdf");
    }

    // Formato tareo de RR. HH.: grilla por día del mes, una hoja para PLANILLA y otra para RH
    @GetMapping("/exportar/formato-tareo")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<byte[]> exportarFormatoTareo(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) Long sedeId,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long usuarioId) {
        List<ReporteTareoDTO> datos = getTareoMensual(year, month, sedeId, areaId, usuarioId).getBody();
        if (datos == null) datos = new ArrayList<>();
        Comparator<ReporteTareoDTO> orden = Comparator.comparing(d -> valor(d.getApellidos()).toUpperCase());
        List<ReporteTareoDTO> planilla = datos.stream().filter(d -> !"RH".equalsIgnoreCase(d.getTipoContrato())).sorted(orden).toList();
        List<ReporteTareoDTO> rh = datos.stream().filter(d -> "RH".equalsIgnoreCase(d.getTipoContrato())).sorted(orden).toList();
        String periodo = "MES DE " + MESES[month - 1].toUpperCase() + " DEL " + year;
        String lugar = descripcionFiltros(sedeId, areaId).toUpperCase();
        byte[] archivo = ExportadorReportes.excelFormatoTareo(YearMonth.of(year, month), periodo, lugar, planilla, rh,
                feriadoService.fechasDelMes(YearMonth.of(year, month)));
        return descarga(archivo, XLSX, "formato_tareo_" + year + "_" + month + ".xlsx");
    }

    // Guarda (o borra si viene vacía) la observación mensual de RR. HH. de un trabajador
    @PutMapping("/tareo/observacion")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> guardarObservacionTareo(@RequestBody java.util.Map<String, Object> body) {
        Object uid = body.get("usuarioId");
        Object anio = body.get("year");
        Object mes = body.get("month");
        if (uid == null || anio == null || mes == null) {
            return ResponseEntity.badRequest().body("usuarioId, year y month son obligatorios.");
        }
        Usuario usuario = usuarioRepository.findById(Long.valueOf(uid.toString())).orElse(null);
        if (usuario == null) {
            return ResponseEntity.badRequest().body("Trabajador no encontrado.");
        }
        int y = Integer.parseInt(anio.toString());
        int m = Integer.parseInt(mes.toString());
        if (m < 1 || m > 12) {
            return ResponseEntity.badRequest().body("Mes no válido.");
        }
        String texto = body.get("observacion") == null ? "" : body.get("observacion").toString().trim();
        if (texto.length() > 500) texto = texto.substring(0, 500);

        Optional<ObservacionTareo> existente = observacionTareoRepository.findByUsuarioAndAnioAndMes(usuario, y, m);
        if (texto.isEmpty()) {
            existente.ifPresent(observacionTareoRepository::delete);
            return ResponseEntity.ok("Observación eliminada.");
        }
        ObservacionTareo obs = existente.orElseGet(ObservacionTareo::new);
        obs.setUsuario(usuario);
        obs.setAnio(y);
        obs.setMes(m);
        obs.setTexto(texto);
        observacionTareoRepository.save(obs);
        return ResponseEntity.ok("Observación guardada.");
    }

    private static final List<String> ENCABEZADOS_TAREO = List.of("DNI", "Nombres", "Apellidos", "Días Asig.",
            "Días Asist.", "Justif.", "Faltas", "Tardanzas", "Min. Tardanza", "Hrs Pactadas", "Hrs Reales", "Hrs Extras",
            "Observaciones");

    private static final List<String> ENCABEZADOS_DIARIO = List.of("DNI", "Trabajador", "Sede", "Área", "Turno",
            "Horario", "Entrada", "Salida", "Estado", "Min. Tard.", "Hrs Trab.", "Observación");

    private List<List<Object>> filasTareo(List<ReporteTareoDTO> datos) {
        List<List<Object>> filas = new ArrayList<>();
        if (datos == null) return filas;
        for (ReporteTareoDTO d : datos) {
            filas.add(List.of(valor(d.getDni()), valor(d.getNombres()), valor(d.getApellidos()),
                    d.getDiasAsignados(), d.getDiasAsistidos(), d.getJustificados(), d.getFaltas(), d.getTardanzas(),
                    d.getTotalMinutosTardanza(), d.getHorasEsperadas(), d.getHorasTrabajadasReal(), d.getHorasExtras(),
                    valor(d.getObservacion())));
        }
        return filas;
    }

    private List<List<Object>> filasDiario(List<ReporteDiarioDTO> datos) {
        List<List<Object>> filas = new ArrayList<>();
        if (datos == null) return filas;
        for (ReporteDiarioDTO d : datos) {
            filas.add(List.of(valor(d.getDni()), valor(d.getApellidos()) + ", " + valor(d.getNombres()),
                    d.getSede(), d.getArea(), valor(d.getTurno()),
                    d.getHoraInicioTurno() + " - " + d.getHoraFinTurno(),
                    d.getHoraEntrada() != null ? d.getHoraEntrada().withNano(0).toString() : "-",
                    d.getHoraSalida() != null ? d.getHoraSalida().withNano(0).toString() : "-",
                    d.getEstado(), d.getMinutosTardanza(), d.getHorasTrabajadas(), valor(d.getObservacion())));
        }
        return filas;
    }

    private String valor(String s) {
        return s == null ? "" : s;
    }

    private String tituloTareo(int year, int month) {
        return "Reporte Mensual de Tareo - " + MESES[month - 1] + " " + year;
    }

    private String tituloDiario(LocalDate fecha) {
        return "Reporte Diario de Asistencia - " + fecha.format(FORMATO_FECHA);
    }

    private String descripcionFiltros(Long sedeId, Long areaId) {
        String sede = sedeId == null ? "Todas" : sedeRepository.findById(sedeId).map(Sede::getNombre).orElse("ID " + sedeId);
        String area = areaId == null ? "Todas" : areaRepository.findById(areaId).map(Area::getNombre).orElse("ID " + areaId);
        return "Sede: " + sede + "   |   Área: " + area;
    }

    private ResponseEntity<byte[]> descarga(byte[] archivo, MediaType tipo, String nombre) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(tipo);
        headers.setContentDispositionFormData("attachment", nombre);
        return ResponseEntity.ok().headers(headers).body(archivo);
    }

    // Encierra el campo entre comillas si contiene separador, comillas o saltos de línea
    private String csvCampo(String valor) {
        if (valor == null) return "";
        if (valor.contains(",") || valor.contains("\"") || valor.contains("\n")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}
