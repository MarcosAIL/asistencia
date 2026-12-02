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

    private static final String IP = "200.1.1.1";
    private static final String OTRA_IP = "190.2.2.2";

    @Test
    void cincoFallosSeguidosBloqueanEseEquipo() {
        for (int i = 1; i <= 4; i++) {
            assertFalse(servicio.registrarFallo("op1", IP));
        }
        assertTrue(servicio.registrarFallo("op1", IP));
        assertEquals(Optional.of(15L), servicio.minutosRestantes("op1", IP));
        assertNotNull(usuario.getBloqueadoHasta(), "queda el aviso para el administrador");
    }

    @Test
    void elDuenoSigueEntrandoDesdeSuCelular() {
        for (int i = 0; i < 5; i++) servicio.registrarFallo("op1", IP); // alguien intenta desde otro equipo

        assertTrue(servicio.minutosRestantes("op1", OTRA_IP).isEmpty());
    }

    @Test
    void elBloqueoVenceSolo() {
        for (int i = 0; i < 5; i++) servicio.registrarFallo("op1", IP);

        reloj.avanzarMinutos(10);
        assertEquals(Optional.of(5L), servicio.minutosRestantes("op1", IP));
        reloj.avanzarMinutos(6);
        assertTrue(servicio.minutosRestantes("op1", IP).isEmpty());
    }

    @Test
    void unLoginCorrectoReiniciaElContador() {
        for (int i = 0; i < 4; i++) servicio.registrarFallo("op1", IP);
        servicio.registrarExito("op1", IP);

        for (int i = 0; i < 4; i++) {
            assertFalse(servicio.registrarFallo("op1", IP), "el contador volvió a cero");
        }
    }

    @Test
    void elAdministradorQuitaTodosLosBloqueos() {
        for (int i = 0; i < 5; i++) servicio.registrarFallo("op1", IP);

        servicio.desbloquear(usuario);

        assertTrue(servicio.minutosRestantes("op1", IP).isEmpty());
        assertNull(usuario.getBloqueadoHasta());
    }

    @Test
    void usuarioInexistenteNoSeBloquea() {
        for (int i = 0; i < 10; i++) {
            assertFalse(servicio.registrarFallo("nadie", IP));
        }
        assertTrue(servicio.minutosRestantes("nadie", IP).isEmpty());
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
