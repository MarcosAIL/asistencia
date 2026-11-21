package com.asistencia.backend.services;

import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Protege el login contra quien prueba contraseñas sin parar: tras {@code maxIntentos} fallos seguidos
 * la cuenta queda bloqueada {@code minutosBloqueo} minutos. Un login correcto reinicia el contador.
 */
@Service
public class BloqueoLoginService {

    private final UsuarioRepository usuarioRepository;
    private final int maxIntentos;
    private final int minutosBloqueo;
    private final Clock reloj;

    public BloqueoLoginService(UsuarioRepository usuarioRepository,
                               @Value("${app.login.max-intentos:5}") int maxIntentos,
                               @Value("${app.login.minutos-bloqueo:15}") int minutosBloqueo,
                               Clock reloj) {
        this.usuarioRepository = usuarioRepository;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
        this.reloj = reloj;
    }

    /** Minutos que faltan para desbloquear la cuenta, o vacío si puede intentar entrar. */
    public Optional<Long> minutosRestantes(String username) {
        return usuarioRepository.findByUsername(username)
                .map(Usuario::getBloqueadoHasta)
                .filter(hasta -> hasta.isAfter(ahora()))
                .map(hasta -> Math.max(1, (long) Math.ceil(Duration.between(ahora(), hasta).getSeconds() / 60.0)));
    }

    /** Suma un intento fallido; devuelve true si con este intento la cuenta quedó bloqueada. */
    @Transactional
    public boolean registrarFallo(String username) {
        Optional<Usuario> usuario = usuarioRepository.findByUsername(username);
        if (usuario.isEmpty()) {
            return false; // usuario inexistente: no hay cuenta que bloquear
        }
        Usuario u = usuario.get();
        int intentos = (u.getIntentosFallidos() == null ? 0 : u.getIntentosFallidos()) + 1;
        boolean bloquear = intentos >= maxIntentos;
        u.setIntentosFallidos(bloquear ? 0 : intentos);
        if (bloquear) {
            u.setBloqueadoHasta(ahora().plusMinutes(minutosBloqueo));
        }
        usuarioRepository.save(u);
        return bloquear;
    }

    @Transactional
    public void registrarExito(String username) {
        usuarioRepository.findByUsername(username).ifPresent(this::desbloquear);
    }

    /** Quita el bloqueo y el contador (lo usa el admin al editar al usuario). */
    public void desbloquear(Usuario u) {
        if ((u.getIntentosFallidos() != null && u.getIntentosFallidos() > 0) || u.getBloqueadoHasta() != null) {
            u.setIntentosFallidos(0);
            u.setBloqueadoHasta(null);
            usuarioRepository.save(u);
        }
    }

    public int getMinutosBloqueo() {
        return minutosBloqueo;
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }
}
