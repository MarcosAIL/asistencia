package com.asistencia.backend.services;

import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CambioPasswordServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UsuarioRepository repo;
    private Usuario usuario;
    private CambioPasswordService servicio;

    @BeforeEach
    void setUp() {
        repo = mock(UsuarioRepository.class);
        usuario = new Usuario("op1", encoder.encode("71234567"), "Ana", "Pérez", "71234567", null);
        usuario.setId(10L);
        when(repo.findByUsername("op1")).thenReturn(Optional.of(usuario));
        when(repo.findById(10L)).thenReturn(Optional.of(usuario));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        servicio = new CambioPasswordService(repo, encoder);
    }

    @Test
    void contrasenaIgualAlDniObligaACambiarla() {
        assertTrue(servicio.debeCambiarAlIngresar("op1", "71234567"));
        assertTrue(usuario.getDebeCambiarPassword());
    }

    @Test
    void contrasenaPropiaNoObligaACambiarla() {
        assertFalse(servicio.debeCambiarAlIngresar("op1", "MiClave2026"));
        verify(repo, never()).save(any());
    }

    @Test
    void cambioCorrectoQuitaLaObligacion() {
        usuario.setDebeCambiarPassword(true);
        servicio.cambiar(10L, "71234567", "MiClave2026");
        assertFalse(usuario.getDebeCambiarPassword());
        assertTrue(encoder.matches("MiClave2026", usuario.getPassword()));
    }

    @Test
    void rechazaContrasenaActualIncorrecta() {
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(10L, "otra", "MiClave2026"));
    }

    @Test
    void rechazaContrasenaCortaOIgualAlDni() {
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(10L, "71234567", "corta"));
        usuario.setPassword(encoder.encode("ClaveVieja1"));
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(10L, "ClaveVieja1", "71234567"));
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(10L, "ClaveVieja1", "ClaveVieja1"));
    }
}
