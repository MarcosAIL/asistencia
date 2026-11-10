package com.asistencia.backend.payload.response;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
public class ReporteTareoDTO {
    private Long usuarioId;
    private String nombres;
    private String apellidos;
    private String dni;

    // Datos laborales del formato de tareo
    private LocalDate fechaIngreso;
    private String tipoContrato; // PLANILLA o RH
    private String banco;
    private String numeroCuenta;
    private String regimenPensionario;

    private int diasAsignados;
    private int diasAsistidos;
    private int justificados; // días sin marcación justificados por el supervisor (no cuentan como falta)
    private int faltas;
    private int tardanzas;

    private long totalMinutosTardanza;
    private double horasTrabajadasReal;
    private double horasEsperadas;
    private double horasExtras;

    // Formato tareo: un código por día del mes (índice 0 = día 1).
    // 1 = laboró, 2 = descanso, 0 = falta, V/CITT/DM/LS/F = ausencia registrada, J = justificado (otro motivo),
    // "" = día aún no vencido o anterior a su fecha de ingreso
    private List<String> dias = new ArrayList<>();
    private int diasLaborados;

    // Observación mensual de RR. HH.
    private String observacion;
}
