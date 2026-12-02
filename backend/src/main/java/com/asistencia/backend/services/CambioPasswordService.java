package com.asistencia.backend.services;

import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

// Contraseña inicial obligatoria de cambiar: la que asigna el admin o la importación por Excel
// (por defecto el DNI) la conocen otras personas, así que el trabajador la reemplaza en su primer ingreso.
@Service
public class CambioPasswordService {
    public static final int LONGITUD_MINIMA = 8;

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder encoder;

    public CambioPasswordService(UsuarioRepository usuarioRepository, PasswordEncoder encoder) {
        this.usuarioRepository = usuarioRepository;
        this.encoder = encoder;
    }

    // Se llama tras un login correcto, con la contraseña en texto plano que acaba de verificarse.
    // También marca a los usuarios antiguos cuya contraseña sigue siendo su DNI o su usuario.
    @Transactional
    public boolean debeCambiarAlIngresar(String username, String passwordIngresada) {
        Usuario usuario = usuarioRepository.findByUsername(username).orElse(null);
        if (usuario == null) return false;
        if (Boolean.TRUE.equals(usuario.getDebeCambiarPassword())) return true;
        if (esPredecible(usuario, passwordIngresada)) {
            usuario.setDebeCambiarPassword(true);
            usuarioRepository.save(usuario);
            return true;
        }
        return false;
    }

    @Transactional
    public void cambiar(Long usuarioId, String passwordActual, String passwordNueva) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
        if (!encoder.matches(passwordActual, usuario.getPassword())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta.");
        }
        String nueva = passwordNueva == null ? "" : passwordNueva;
        if (nueva.length() < LONGITUD_MINIMA) {
            throw new IllegalArgumentException("La nueva contraseña debe tener al menos " + LONGITUD_MINIMA + " caracteres.");
        }
        if (nueva.equals(passwordActual)) {
            throw new IllegalArgumentException("La nueva contraseña debe ser distinta de la actual.");
        }
        if (esPredecible(usuario, nueva)) {
            throw new IllegalArgumentException("La nueva contraseña no puede ser su DNI ni su nombre de usuario.");
        }
        usuario.setPassword(encoder.encode(nueva));
        usuario.setDebeCambiarPassword(false);
        usuario.setPasswordCambiadoEn(LocalDateTime.now());
        usuarioRepository.save(usuario);
    }

    private boolean esPredecible(Usuario usuario, String password) {
        if (password == null) return false;
        String p = password.trim();
        return (usuario.getDni() != null && p.equalsIgnoreCase(usuario.getDni().trim()))
                || (usuario.getUsername() != null && p.equalsIgnoreCase(usuario.getUsername().trim()));
    }
}
