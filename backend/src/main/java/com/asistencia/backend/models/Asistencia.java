package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "asistencias",
       // Una asistencia por turno asignado. Las filas sin turno (vacaciones, licencias, registros
       // antiguos) tienen asignacion_id NULL y MySQL permite varios NULL en un índice único.
       uniqueConstraints = @UniqueConstraint(name = "uk_asistencia_asignacion", columnNames = {"asignacion_id"}),
       indexes = @Index(name = "idx_asistencia_usuario_fecha", columnList = "usuario_id, fecha"))
@Data
@NoArgsConstructor
public class Asistencia {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "usuario_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "password"})
    private Usuario usuario;

    @Column(nullable = false)
    private LocalDate fecha;

    // Turno al que pertenece esta asistencia (un trabajador puede tener varios turnos el mismo día).
    // NULL = registro de día completo: vacaciones, licencias o asistencias anteriores a este cambio.
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "asignacion_id")
    @com.fasterxml.jackson.annotation.JsonIgnore
    private AsignacionTurno asignacion;

    // Datos del turno para la pantalla (sin serializar la asignación completa)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    public Long getAsignacionId() {
        return asignacion != null ? asignacion.getId() : null;
    }

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    public String getTurnoNombre() {
        return asignacion != null && asignacion.getTurno() != null ? asignacion.getTurno().getNombre() : null;
    }

    private LocalTime horaEntrada;
    private LocalTime horaSalida;

    private Double latitudEntrada;
    private Double longitudEntrada;
    
    private Double latitudSalida;
    private Double longitudSalida;

    // Sede y área donde se realizó la marcación de entrada (asociación marcación–sede–área–turno)
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sede_id")
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Sede sede;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "area_id")
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Area area;

    // Marcaciones hechas sin internet (QR impreso de la sede) y sincronizadas después
    private Boolean entradaSinConexion;
    private Boolean salidaSinConexion;

    // Celular con el que se marcó: un mismo celular no puede marcar por dos trabajadores en pocas horas.
    // No se envía en el JSON (es un identificador técnico del equipo).
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(length = 100)
    private String dispositivoEntrada;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(length = 100)
    private String dispositivoSalida;

    @Column(length = 50)
    private String estado; // PUNTUAL, TARDANZA, FALTA, INCOMPLETO, JUSTIFICADO

    @Column(length = 255)
    private String motivoJustificacion;

    // Tipo de ausencia justificada para el tareo: V, CITT, DM, LS, F (null = otro motivo)
    @Column(length = 10)
    private String tipoAusencia;

    // Observación libre del supervisor sobre el día (se muestra en reportes)
    @Column(length = 500)
    private String observacion;

    // Sustento PDF (cita médica, certificado...): nombre interno en disco y nombre original del archivo
    @Column(length = 80)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String sustentoArchivo;

    @Column(length = 255)
    private String sustentoNombre;
}
