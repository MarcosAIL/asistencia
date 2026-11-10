package com.asistencia.backend.payload.request;

import lombok.Data;
import java.time.LocalTime;

@Data
public class AsistenciaUpdateRequest {
    private LocalTime horaEntrada;
    private LocalTime horaSalida;
    private String estado;
    private String motivoCambio; // MANDATORIO para modificaciones manuales
    private String tipoAusencia; // V, CITT, DM, LS, F (solo si el estado es JUSTIFICADO)
    private String observacion;
}
