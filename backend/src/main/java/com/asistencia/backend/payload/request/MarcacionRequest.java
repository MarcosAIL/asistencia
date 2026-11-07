package com.asistencia.backend.payload.request;

import lombok.Data;

@Data
public class MarcacionRequest {
    private String qrToken; // Identificador encriptado o token del QR
    private Double latitud;
    private Double longitud;
    private String tipo; // "ENTRADA" o "SALIDA"

    // Marcación hecha sin internet y enviada después desde la cola del celular.
    // La hora de la marcación es la del QR (firmada por el kiosco), no la del celular.
    private Boolean sinConexion;
    private Long horaEscaneo; // reloj del celular al escanear (ms)
    private Long horaEnvio;   // reloj del celular al enviar (ms), para corregir el desfase de su reloj
}
