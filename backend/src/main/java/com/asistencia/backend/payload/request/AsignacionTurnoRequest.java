package com.asistencia.backend.payload.request;

import lombok.Data;
import java.time.LocalDate;

@Data
public class AsignacionTurnoRequest {
    private Long usuarioId;
    private Long turnoId;
    private LocalDate fecha;
    private Long sedeOverrideId;
    private Long areaOverrideId;
    private String justificacion;
}
