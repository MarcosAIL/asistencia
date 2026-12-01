package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CambioPasswordRequest {
    @NotBlank
    private String passwordActual;

    @NotBlank
    private String passwordNueva;
}
