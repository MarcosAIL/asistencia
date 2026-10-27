package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AreaRequest {
    @NotBlank
    private String nombre;

    @NotNull
    private Long sedeId;
}
