package com.asistencia.backend.payload.request;

import lombok.Data;

@Data
public class MarcacionRequest {
    private Double latitud;
    private Double longitud;
    private String tipo; // "ENTRADA" o "SALIDA"
    private String dispositivo; // identificador del celular (Android ID en el APK; aleatorio guardado en el navegador)

    // Marcación hecha sin internet escaneando el QR impreso de la sede, enviada después desde el celular
    private Boolean sinConexion;
    private String qrToken;   // contenido del QR impreso (solo sin conexión)
    private Long horaEscaneo; // reloj del celular al escanear (ms)
    private Long horaEnvio;   // reloj del celular al enviar (ms), para corregir el desfase de su reloj
}
