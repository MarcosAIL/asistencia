package com.asistencia.backend.services;

/** Petición válida en forma pero rechazada por una regla del negocio: se responde 400 con este mensaje. */
public class ReglaNegocioException extends RuntimeException {
    public ReglaNegocioException(String mensaje) {
        super(mensaje);
    }
}
