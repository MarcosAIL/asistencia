package com.asistencia.backend.payload.response;

import lombok.Data;

@Data
public class ReporteTareoDTO {
    private Long usuarioId;
    private String nombres;
    private String apellidos;
    private String dni;
    
    private int diasAsignados;
    private int diasAsistidos;
    private int justificados; // días sin marcación justificados por el supervisor (no cuentan como falta)
    private int faltas;
    private int tardanzas;
    
    private long totalMinutosTardanza;
    private double horasTrabajadasReal;
    private double horasEsperadas;
    private double horasExtras;
}
