package com.asistencia.backend.controllers;

import com.asistencia.backend.services.RespaldoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

// Respaldos de la base de datos: solo el administrador los ve, genera y descarga
@RestController
@RequestMapping("/api/respaldos")
@PreAuthorize("hasRole('ADMIN')")
public class RespaldoController {

    private static final Logger log = LoggerFactory.getLogger(RespaldoController.class);

    private final RespaldoService respaldoService;

    public RespaldoController(RespaldoService respaldoService) {
        this.respaldoService = respaldoService;
    }

    @GetMapping
    public ResponseEntity<?> listar() throws IOException {
        return ResponseEntity.ok(respaldoService.listar());
    }

    @PostMapping
    public ResponseEntity<?> generar() {
        try {
            return ResponseEntity.ok(respaldoService.generar());
        } catch (Exception e) {
            log.error("No se pudo generar el respaldo", e);
            return ResponseEntity.internalServerError().body("No se pudo generar el respaldo. Revisa el registro del servidor.");
        }
    }

    @GetMapping("/{nombre}")
    public ResponseEntity<?> descargar(@PathVariable String nombre) {
        return respaldoService.archivo(nombre)
                .<ResponseEntity<?>>map(p -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
                        .body(new FileSystemResource(p)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
