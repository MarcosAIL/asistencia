package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
public class AsistenciaManualCreateRequest {
    @NotNull(message = "El id de usuario es obligatorio")
    private Long usuarioId;

    @NotNull(message = "La fecha es obligatoria")
    private LocalDate fecha;

    private LocalTime horaEntrada;
    private LocalTime horaSalida;

    @NotBlank(message = "El estado es obligatorio")
    private String estado; // PUNTUAL, TARDANZA, FALTA, JUSTIFICADO

    @NotBlank(message = "El motivo de justificación es mandatorio para auditoría")
    private String motivoJustificacion;

    // Turno al que corresponde (obligatorio solo si ese día tiene varios turnos)
    private Long asignacionId;

    private String tipoAusencia; // V, CITT, DM, LS, F (solo si el estado es JUSTIFICADO)
    private String observacion;
}
