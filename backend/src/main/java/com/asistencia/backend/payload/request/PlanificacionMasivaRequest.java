package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;

@Data
public class PlanificacionMasivaRequest {
    @NotNull(message = "El id del área es obligatorio")
    private Long areaId;

    @NotNull(message = "El id del turno es obligatorio")
    private Long turnoId;

    @NotNull(message = "La fecha de inicio es obligatoria")
    private LocalDate fechaInicio;

    @NotNull(message = "La fecha de fin es obligatoria")
    private LocalDate fechaFin;

    private String justificacion; // Para programaciones especiales o que incluyan descansos
    private Boolean omitirDiasDescanso = true; // Por defecto no se asigna en días de descanso del personal
}
