package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PlantillaHorarioRequest {
    @NotBlank
    private String nombre;

    private String descripcion;

    @NotNull
    private Long turnoId;

    private String diasLaborables;
    private String diaDescanso;
}
