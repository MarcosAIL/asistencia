package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "auditoria_asistencias")
@Data
@NoArgsConstructor
public class AuditoriaAsistencia {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "asistencia_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Asistencia asistencia;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "supervisor_responsable_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "password"})
    private Usuario supervisorResponsable;

    @Column(nullable = false)
    private LocalDateTime fechaModificacion;

    @Column(length = 100)
    private String campoModificado;

    @Column(length = 255)
    private String valorAnterior;

    @Column(length = 255)
    private String valorNuevo;

    @Column(length = 255)
    private String motivoCambio;
}
