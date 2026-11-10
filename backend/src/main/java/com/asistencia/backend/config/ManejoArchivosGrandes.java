package com.asistencia.backend.config;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

// Si se sube un archivo mayor al límite, Spring lo rechaza antes de llegar al controlador:
// aquí se devuelve un mensaje claro en lugar de un error 500
@RestControllerAdvice
public class ManejoArchivosGrandes {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> archivoMuyGrande(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest().body("El archivo supera el máximo de 5 MB.");
    }
}
