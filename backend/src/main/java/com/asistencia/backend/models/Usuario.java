package com.asistencia.backend.models;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "usuarios",
       uniqueConstraints = {
           @UniqueConstraint(columnNames = "username"),
           @UniqueConstraint(columnNames = "dni")
       })
@Data
@NoArgsConstructor
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 50)
    private String username;

    @NotBlank
    @Size(max = 120)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY) // Nunca exponer el hash en respuestas JSON
    private String password;

    @NotBlank
    @Size(max = 100)
    private String nombres;

    @NotBlank
    @Size(max = 100)
    private String apellidos;

    @NotBlank
    @Size(max = 15)
    private String dni;

    @Size(max = 20)
    private String telefono;

    private Boolean activo = true;

    private Boolean eliminado = false;

    @Column(length = 20)
    private String diaDescanso; // LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO, DOMINGO

    // Datos laborales que pide el formato de tareo
    private java.time.LocalDate fechaIngreso;

    @Column(length = 20)
    private String tipoContrato; // PLANILLA o RH (recibo por honorarios)

    @Column(length = 60)
    private String banco;

    @Column(length = 40)
    private String numeroCuenta;

    @Column(length = 40)
    private String regimenPensionario; // ONP, INTEGRA, PRIMA, PROFUTURO, HABITAT

    // Bloqueo de login tras varios intentos fallidos seguidos (se reinicia al entrar bien o al editar el usuario)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private Integer intentosFallidos = 0;

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private java.time.LocalDateTime bloqueadoHasta;

    // La contraseña la puso otra persona (admin, importación por Excel) o es igual al DNI/usuario:
    // el trabajador debe cambiarla antes de usar el sistema
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private Boolean debeCambiarPassword = false;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "usuario_roles",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "rol_id"))
    private Set<Rol> roles = new HashSet<>();

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "usuario_areas",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "area_id"))
    private Set<Area> areas = new HashSet<>();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "categoria_id")
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
    private Categoria categoria;

    public Usuario(String username, String password, String nombres, String apellidos, String dni, String telefono) {
        this.username = username;
        this.password = password;
        this.nombres = nombres;
        this.apellidos = apellidos;
        this.dni = dni;
        this.telefono = telefono;
    }
}
