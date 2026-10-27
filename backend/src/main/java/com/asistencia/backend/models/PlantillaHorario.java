package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "plantillas_horarios")
@Data
@NoArgsConstructor
public class PlantillaHorario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre; // Ej: "Jardinería 6x1 Mañana", "Rotativo 24x48", "Limpieza Hospitalaria Mañana"

    @Column(length = 255)
    private String descripcion;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "turno_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Turno turno;

    @Column(length = 150)
    private String diasLaborables; // Ej: "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES,SABADO"

    @Column(length = 20)
    private String diaDescanso; // Ej: "DOMINGO"

    private Boolean activa = true;

    public PlantillaHorario(String nombre, String descripcion, Turno turno, String diasLaborables, String diaDescanso) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.turno = turno;
        this.diasLaborables = diasLaborables;
        this.diaDescanso = diaDescanso;
        this.activa = true;
    }
}
