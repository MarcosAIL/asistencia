package com.asistencia.backend.payload.request;

import lombok.Data;
import java.time.LocalTime;

@Data
public class AsistenciaUpdateRequest {
    private LocalTime horaEntrada;
    private LocalTime horaSalida;
    private String estado;
    private String motivoCambio; // MANDATORIO para modificaciones manuales
}
