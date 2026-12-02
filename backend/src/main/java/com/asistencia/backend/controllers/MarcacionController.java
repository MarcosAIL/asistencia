package com.asistencia.backend.controllers;

import com.asistencia.backend.payload.request.MarcacionRequest;
import com.asistencia.backend.services.MarcacionService;
import com.asistencia.backend.services.QrSedeService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Marcación de asistencia y QR impreso de la sede. Las reglas están en {@link MarcacionService} y
 * {@link QrSedeService}; aquí solo se traducen a respuestas HTTP.
 */
@RestController
@RequestMapping("/api/marcacion")
public class MarcacionController {

    private final MarcacionService marcacionService;
    private final QrSedeService qrSedeService;

    public MarcacionController(MarcacionService marcacionService, QrSedeService qrSedeService) {
        this.marcacionService = marcacionService;
        this.qrSedeService = qrSedeService;
    }

    @PostMapping
    public ResponseEntity<String> registrarMarcacion(@RequestBody MarcacionRequest request, Authentication authentication) {
        MarcacionService.Resultado resultado = marcacionService.registrar(authentication.getName(), request);
        return resultado.aceptada()
                ? ResponseEntity.ok(resultado.mensaje())
                : ResponseEntity.badRequest().body(resultado.mensaje());
    }

    // Ver el QR impreso de la sede (se crea la primera vez que se pide)
    @GetMapping("/qr-sede")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> verQrSede(@RequestParam Long sedeId) {
        return qrSedeService.ver(sedeId).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.badRequest().body("Sede no encontrada."));
    }

    // Actualizar el QR: los impresos anteriores (y sus fotos) dejan de servir para marcar
    @PostMapping("/qr-sede/actualizar")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> actualizarQrSede(@RequestParam Long sedeId) {
        return qrSedeService.actualizar(sedeId).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.badRequest().body("Sede no encontrada."));
    }
}
