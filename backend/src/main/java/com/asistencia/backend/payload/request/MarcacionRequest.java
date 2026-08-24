package com.asistencia.backend.payload.request;

import lombok.Data;

@Data
public class MarcacionRequest {
    private String qrToken; // Identificador encriptado o token del QR
    private Double latitud;
    private Double longitud;
    private String tipo; // "ENTRADA" o "SALIDA"
}
