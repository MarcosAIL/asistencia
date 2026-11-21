package com.asistencia.backend.services;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FeriadoServiceTest {

    @Test
    void domingoDePascuaConocido() {
        assertEquals(LocalDate.of(2025, 4, 20), FeriadoService.domingoDePascua(2025));
        assertEquals(LocalDate.of(2026, 4, 5), FeriadoService.domingoDePascua(2026));
        assertEquals(LocalDate.of(2027, 3, 28), FeriadoService.domingoDePascua(2027));
    }

    @Test
    void feriadosNacionalesDelPeru2026() {
        Map<LocalDate, String> f = FeriadoService.nacionalesPeru(2026);

        assertEquals(16, f.size());
        assertEquals("Jueves Santo", f.get(LocalDate.of(2026, 4, 2)));
        assertEquals("Viernes Santo", f.get(LocalDate.of(2026, 4, 3)));
        assertEquals("Combate de Angamos", f.get(LocalDate.of(2026, 10, 8)));
        assertTrue(f.containsKey(LocalDate.of(2026, 7, 28)));
        assertTrue(f.containsKey(LocalDate.of(2026, 12, 25)));
    }
}
