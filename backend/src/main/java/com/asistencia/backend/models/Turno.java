package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalTime;

@Entity
@Table(name = "turnos")
@Data
@NoArgsConstructor
public class Turno {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false)
    private LocalTime horaInicio;

    @Column(nullable = false)
    private LocalTime horaFin;

    private Boolean esNocturno = false;

    // El turno termina al día siguiente: nocturno (19:00-07:00) o de 24 horas (07:00-07:00)
    public boolean cruzaMedianoche() {
        return !horaFin.isAfter(horaInicio);
    }

    // Duración en minutos; un turno con inicio igual al fin dura 24 horas
    public long duracionMinutos() {
        long minutos = java.time.Duration.between(horaInicio, horaFin).toMinutes();
        return cruzaMedianoche() ? minutos + 24 * 60 : minutos;
    }
}
