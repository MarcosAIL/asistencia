package com.asistencia.backend.services;

import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protege el login contra quien prueba contraseñas sin parar: tras {@code maxIntentos} fallos seguidos
 * desde un mismo equipo (IP), ese equipo no puede intentar con esa cuenta durante {@code minutosBloqueo}
 * minutos. El dueño de la cuenta sigue entrando desde su propio celular: así nadie puede dejar sin acceso
 * a otra persona (ni al administrador) escribiendo contraseñas malas a propósito.
 * Un login correcto desde ese equipo reinicia el contador. Los contadores viven en memoria.
 */
@Service
public class BloqueoLoginService {

    // Intentos fallidos seguidos, fin del bloqueo (si lo hay) y momento del último fallo
    private record Estado(int intentos, LocalDateTime bloqueadoHasta, LocalDateTime ultimoFallo) {}

    private final UsuarioRepository usuarioRepository;
    private final int maxIntentos;
    private final int minutosBloqueo;
    private final Clock reloj;
    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    public BloqueoLoginService(UsuarioRepository usuarioRepository,
                               @Value("${app.login.max-intentos:5}") int maxIntentos,
                               @Value("${app.login.minutos-bloqueo:15}") int minutosBloqueo,
                               Clock reloj) {
        this.usuarioRepository = usuarioRepository;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
        this.reloj = reloj;
    }

    private static String clave(String username, String ip) {
        return (username == null ? "" : username.trim().toLowerCase(Locale.ROOT)) + "|" + ip;
    }

    /** Minutos que faltan para que este equipo pueda volver a intentar con la cuenta, o vacío si puede. */
    public Optional<Long> minutosRestantes(String username, String ip) {
        limpiarVencidos();
        Estado e = estados.get(clave(username, ip));
        if (e == null || e.bloqueadoHasta() == null || !e.bloqueadoHasta().isAfter(ahora())) return Optional.empty();
        return Optional.of(Math.max(1, (long) Math.ceil(Duration.between(ahora(), e.bloqueadoHasta()).getSeconds() / 60.0)));
    }

    /** Suma un intento fallido desde este equipo; devuelve true si con este intento quedó bloqueado. */
    public boolean registrarFallo(String username, String ip) {
        limpiarVencidos();
        Optional<Usuario> usuario = usuarioRepository.findByUsername(username);
        if (usuario.isEmpty()) {
            return false; // usuario inexistente: no hay cuenta que proteger
        }
        String k = clave(username, ip);
        Estado anterior = estados.get(k);
        int intentos = (anterior == null || anterior.bloqueadoHasta() != null ? 0 : anterior.intentos()) + 1;
        if (intentos < maxIntentos) {
            estados.put(k, new Estado(intentos, null, ahora()));
            return false;
        }
        LocalDateTime hasta = ahora().plusMinutes(minutosBloqueo);
        estados.put(k, new Estado(0, hasta, ahora()));
        // Solo informativo: el panel muestra al administrador que alguien está probando contraseñas
        Usuario u = usuario.get();
        u.setBloqueadoHasta(hasta);
        usuarioRepository.save(u);
        return true;
    }

    public void registrarExito(String username, String ip) {
        estados.remove(clave(username, ip));
    }

    /** Quita los bloqueos de la cuenta en todos los equipos (lo usa el admin al guardar al usuario). */
    public void desbloquear(Usuario u) {
        String prefijo = clave(u.getUsername(), "");
        estados.keySet().removeIf(k -> k.startsWith(prefijo));
        u.setBloqueadoHasta(null);
    }

    public int getMinutosBloqueo() {
        return minutosBloqueo;
    }

    // Se olvidan los bloqueos vencidos y los intentos sin actividad durante un período de bloqueo
    private void limpiarVencidos() {
        LocalDateTime ahora = ahora();
        LocalDateTime inactivo = ahora.minusMinutes(minutosBloqueo);
        estados.values().removeIf(e -> e.bloqueadoHasta() != null
                ? !e.bloqueadoHasta().isAfter(ahora)
                : e.ultimoFallo().isBefore(inactivo));
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }
}
