package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

// Registro de una ausencia que abarca varios días (vacaciones, descanso médico, licencia, etc.)
@Data
public class AusenciaRangoRequest {
    @NotNull(message = "El trabajador es obligatorio")
    private Long usuarioId;

    @NotNull(message = "La fecha de inicio es obligatoria")
    private LocalDate desde;

    @NotNull(message = "La fecha de fin es obligatoria")
    private LocalDate hasta;

    @NotBlank(message = "El tipo de ausencia es obligatorio")
    private String tipoAusencia; // V, CITT, DM, LS, F

    @NotBlank(message = "El motivo es obligatorio para auditoría")
    private String motivo;

    private String observacion;
}
