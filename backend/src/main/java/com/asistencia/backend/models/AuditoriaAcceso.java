package com.asistencia.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "auditorias_accesos")
@Data
@NoArgsConstructor
public class AuditoriaAcceso {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(length = 50)
    private String ipAddress;

    @Column(nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false)
    private Boolean exito;

    @Column(length = 255)
    private String mensaje;

    @Column(length = 255)
    private String userAgent;

    public AuditoriaAcceso(String username, String ipAddress, LocalDateTime fechaHora, Boolean exito, String mensaje, String userAgent) {
        this.username = username;
        this.ipAddress = ipAddress;
        this.fechaHora = fechaHora;
        this.exito = exito;
        this.mensaje = mensaje;
        this.userAgent = userAgent;
    }
}
