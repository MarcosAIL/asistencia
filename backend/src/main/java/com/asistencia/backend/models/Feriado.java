package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

// Día feriado: quien no trabaja ese día sale "F" (feriado gozado) en el tareo y no se le cuenta falta
@Entity
@Table(name = "feriados", uniqueConstraints = @UniqueConstraint(name = "uk_feriado_fecha", columnNames = "fecha"))
@Data
@NoArgsConstructor
public class Feriado {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false, length = 120)
    private String descripcion;

    public Feriado(LocalDate fecha, String descripcion) {
        this.fecha = fecha;
        this.descripcion = descripcion;
    }
}
