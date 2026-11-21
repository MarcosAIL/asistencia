package com.asistencia.backend.services;

import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BloqueoLoginServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-10T15:00:00Z");

    private UsuarioRepository repo;
    private Usuario usuario;
    private MutableClock reloj;
    private BloqueoLoginService servicio;

    @BeforeEach
    void setUp() {
        repo = mock(UsuarioRepository.class);
        usuario = new Usuario("op1", "x", "Ana", "Pérez", "1", null);
        when(repo.findByUsername("op1")).thenReturn(Optional.of(usuario));
        when(repo.findByUsername("nadie")).thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        reloj = new MutableClock(T0);
        servicio = new BloqueoLoginService(repo, 5, 15, reloj);
    }

    @Test
    void cincoFallosSeguidosBloqueanLaCuenta() {
        for (int i = 1; i <= 4; i++) {
            assertFalse(servicio.registrarFallo("op1"));
        }
        assertTrue(servicio.registrarFallo("op1"));
        assertEquals(Optional.of(15L), servicio.minutosRestantes("op1"));
    }

    @Test
    void elBloqueoVenceSolo() {
        for (int i = 0; i < 5; i++) servicio.registrarFallo("op1");

        reloj.avanzarMinutos(10);
        assertEquals(Optional.of(5L), servicio.minutosRestantes("op1"));
        reloj.avanzarMinutos(6);
        assertTrue(servicio.minutosRestantes("op1").isEmpty());
    }

    @Test
    void unLoginCorrectoReiniciaElContador() {
        for (int i = 0; i < 4; i++) servicio.registrarFallo("op1");
        servicio.registrarExito("op1");

        assertFalse(servicio.registrarFallo("op1"), "el contador volvió a cero");
        assertEquals(1, usuario.getIntentosFallidos());
    }

    @Test
    void usuarioInexistenteNoSeBloquea() {
        for (int i = 0; i < 10; i++) {
            assertFalse(servicio.registrarFallo("nadie"));
        }
        assertTrue(servicio.minutosRestantes("nadie").isEmpty());
    }

    /** Reloj que se puede adelantar a mano. */
    static final class MutableClock extends Clock {
        private Instant ahora;

        MutableClock(Instant inicio) {
            this.ahora = inicio;
        }

        void avanzarMinutos(long m) {
            ahora = ahora.plusSeconds(m * 60);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }
}
