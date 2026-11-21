package com.asistencia.backend.config;

import com.asistencia.backend.services.ReglaNegocioException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

// Convierte los errores esperados en respuestas 400 con un mensaje claro para la pantalla
@RestControllerAdvice
public class ManejoErrores {

    @ExceptionHandler(ReglaNegocioException.class)
    public ResponseEntity<String> reglaNegocio(ReglaNegocioException e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }

    // Un registro duplicado que la base de datos rechazó (ej. doble clic al guardar)
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<String> registroDuplicado(org.springframework.dao.DataIntegrityViolationException e) {
        return ResponseEntity.status(409).body("El registro ya existe o choca con otro existente. Actualiza la pantalla e inténtalo de nuevo.");
    }

    // Spring rechaza el archivo antes de llegar al controlador si supera el límite configurado
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> archivoMuyGrande(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest().body("El archivo supera el máximo de 5 MB.");
    }
}
