package com.asistencia.backend.payload.response;

import lombok.Data;

import java.time.LocalTime;

// Fila del reporte diario de asistencia: una por cada turno asignado en la fecha consultada
@Data
public class ReporteDiarioDTO {
    private Long usuarioId;
    private String nombres;
    private String apellidos;
    private String dni;

    private String sede;
    private String area;
    private String turno;
    private LocalTime horaInicioTurno;
    private LocalTime horaFinTurno;

    private LocalTime horaEntrada;
    private LocalTime horaSalida;

    // PUNTUAL, TARDANZA, FALTA, JUSTIFICADO, PROGRAMADO (aún no inicia), SIN_MARCAR (turno en curso sin entrada)
    private String estado;
    private long minutosTardanza;
    private double horasTrabajadas;
    private String observacion;
}
