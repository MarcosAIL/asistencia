package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "asistencias",
       uniqueConstraints = @UniqueConstraint(name = "uk_asistencia_usuario_fecha", columnNames = {"usuario_id", "fecha"}))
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

    // Marcaciones hechas sin internet y sincronizadas después (la hora sale del QR firmado por el kiosco)
    private Boolean entradaSinConexion;
    private Boolean salidaSinConexion;

    @Column(length = 50)
    private String estado; // PUNTUAL, TARDANZA, FALTA, INCOMPLETO, JUSTIFICADO

    @Column(length = 255)
    private String motivoJustificacion;
}
