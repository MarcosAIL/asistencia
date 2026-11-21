package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Entity
@Table(name = "asignaciones_turnos",
       // Puede haber varios turnos el mismo día (casos excepcionales), pero no el mismo turno dos veces
       uniqueConstraints = @UniqueConstraint(name = "uk_asignacion_usuario_fecha_turno", columnNames = {"usuario_id", "fecha", "turno_id"}))
@Data
@NoArgsConstructor
public class AsignacionTurno {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "usuario_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "password"})
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "turno_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Turno turno;

    @Column(nullable = false)
    private LocalDate fecha;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sede_override_id")
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Sede sedeOverride;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "area_override_id")
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Area areaOverride;

    @Column(length = 255)
    private String justificacion; // Justificación para asignaciones en días de descanso de volantes (RF10)
}
