package com.asistencia.backend.controllers;

import com.asistencia.backend.services.ImportacionPersonalService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** Carga masiva de personal por Excel: plantilla, exportación y importación. */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
public class PersonalExcelController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ImportacionPersonalService servicio;

    public PersonalExcelController(ImportacionPersonalService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/plantilla")
    public ResponseEntity<byte[]> plantilla() {
        return descarga(servicio.plantilla(), "plantilla-personal.xlsx");
    }

    @GetMapping("/exportar")
    public ResponseEntity<byte[]> exportar() {
        return descarga(servicio.exportar(), "personal.xlsx");
    }

    @PostMapping("/importar")
    public ResponseEntity<ImportacionPersonalService.Resultado> importar(@RequestParam("archivo") MultipartFile archivo)
            throws IOException {
        if (archivo.isEmpty()) {
            return ResponseEntity.badRequest().body(new ImportacionPersonalService.Resultado(false, 0, 0, 0,
                    java.util.List.of(new ImportacionPersonalService.ErrorFila(0, "No se recibió ningún archivo."))));
        }
        return ResponseEntity.ok(servicio.importar(archivo.getInputStream()));
    }

    private static ResponseEntity<byte[]> descarga(byte[] contenido, String nombre) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
                .contentType(XLSX)
                .body(contenido);
    }
}
