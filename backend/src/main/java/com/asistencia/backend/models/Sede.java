package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "sedes")
@Data
@NoArgsConstructor
public class Sede {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 100)
    private String ciudad;

    @Column(length = 100)
    private String provincia;

    @Column(length = 255)
    private String direccion;

    private Double latitud;
    private Double longitud;
    private Double radioPermitido; // en metros, ej: 100.0

    // Minutos después del inicio del turno en los que la entrada aún cuenta como puntual (cada sede decide)
    private Integer toleranciaMinutos;

    public int toleranciaEfectiva() {
        return toleranciaMinutos == null || toleranciaMinutos < 0 ? 0 : toleranciaMinutos;
    }

    // QR impreso de respaldo para marcar sin internet. Nunca se envía en el JSON de la sede:
    // solo lo ven administradores y supervisores en la pantalla "QR de la sede".
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(length = 64)
    private String codigoQr;

    // Código anterior: sigue valiendo para las marcaciones escaneadas antes de actualizarlo
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(length = 64)
    private String codigoQrAnterior;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private java.time.LocalDateTime qrActualizadoEn;
}
