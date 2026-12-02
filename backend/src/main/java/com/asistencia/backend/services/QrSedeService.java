package com.asistencia.backend.services;

import com.asistencia.backend.models.Sede;
import com.asistencia.backend.repository.SedeRepository;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * QR impreso de cada sede: respaldo para marcar cuando no hay internet.
 * Contenido: "ASIS:<sedeId>:<código aleatorio>". Al actualizarlo, los impresos anteriores (y sus fotos)
 * dejan de servir, salvo para las marcaciones escaneadas antes del cambio.
 */
@Service
public class QrSedeService {

    public static final String PREFIJO_QR = "ASIS";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final SedeRepository sedeRepository;
    private final Clock reloj;

    public QrSedeService(SedeRepository sedeRepository, Clock reloj) {
        this.sedeRepository = sedeRepository;
        this.reloj = reloj;
    }

    /** Datos del QR para mostrarlo e imprimirlo (se crea la primera vez); vacío si la sede no existe. */
    public Optional<Map<String, Object>> ver(Long sedeId) {
        return sedeRepository.findById(sedeId).map(sede -> {
            if (sede.getCodigoQr() == null) {
                sede.setCodigoQr(nuevoCodigo());
                sede.setQrActualizadoEn(LocalDateTime.now(reloj));
                sedeRepository.save(sede);
            }
            return respuesta(sede);
        });
    }

    /** Genera un QR nuevo para la sede; vacío si la sede no existe. */
    public Optional<Map<String, Object>> actualizar(Long sedeId) {
        return sedeRepository.findById(sedeId).map(sede -> {
            sede.setCodigoQrAnterior(sede.getCodigoQr());
            sede.setCodigoQr(nuevoCodigo());
            sede.setQrActualizadoEn(LocalDateTime.now(reloj));
            sedeRepository.save(sede);
            return respuesta(sede);
        });
    }

    /**
     * Sede del QR escaneado, o null si el contenido no es válido. El código anterior solo vale para
     * marcaciones escaneadas antes de que se actualizara (el celular pudo guardarla sin internet).
     */
    public Sede sedeDelQr(String contenido, LocalDateTime momentoEscaneo) {
        if (contenido == null) return null;
        String[] partes = contenido.trim().split(":");
        if (partes.length != 3 || !PREFIJO_QR.equals(partes[0])) return null;
        long sedeId;
        try {
            sedeId = Long.parseLong(partes[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        Sede sede = sedeRepository.findById(sedeId).orElse(null);
        if (sede == null || sede.getCodigoQr() == null) return null;
        if (partes[2].equals(sede.getCodigoQr())) return sede;
        boolean anteriorVigente = partes[2].equals(sede.getCodigoQrAnterior())
                && sede.getQrActualizadoEn() != null && momentoEscaneo.isBefore(sede.getQrActualizadoEn());
        return anteriorVigente ? sede : null;
    }

    private static String nuevoCodigo() {
        byte[] bytes = new byte[18];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static Map<String, Object> respuesta(Sede sede) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("sedeId", sede.getId());
        r.put("sede", sede.getNombre());
        r.put("contenido", PREFIJO_QR + ":" + sede.getId() + ":" + sede.getCodigoQr());
        r.put("actualizadoEn", sede.getQrActualizadoEn());
        return r;
    }
}
