package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

// Observación de RR. HH. sobre el tareo de un trabajador en un mes (ej. "Carta de renuncia, labora hasta el 31")
@Entity
@Table(name = "observaciones_tareo",
       uniqueConstraints = @UniqueConstraint(name = "uk_observacion_tareo", columnNames = {"usuario_id", "anio", "mes"}))
@Data
@NoArgsConstructor
public class ObservacionTareo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Usuario usuario;

    @Column(nullable = false)
    private Integer anio;

    @Column(nullable = false)
    private Integer mes;

    @Column(length = 500)
    private String texto;
}
