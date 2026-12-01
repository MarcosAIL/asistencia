package com.asistencia.backend.payload.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {
    @NotBlank
    private String username;

    @NotBlank
    private String password;

    // true desde el APK: la sesión se guarda en el celular y dura más (jwt.expiracion-recordar-dias)
    private Boolean recordar;
}
