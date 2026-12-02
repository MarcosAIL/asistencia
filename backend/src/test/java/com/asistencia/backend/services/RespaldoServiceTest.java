package com.asistencia.backend.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class RespaldoServiceTest {

    @Test
    void escapaLosCaracteresEspecialesDeMysql() {
        assertEquals("NULL", RespaldoService.texto(null));
        assertEquals("'O\\'Brien'", RespaldoService.texto("O'Brien"));
        assertEquals("'a\\\\b'", RespaldoService.texto("a\\b"));
        assertEquals("'línea 1\\nlínea 2'", RespaldoService.texto("línea 1\nlínea 2"));
    }

    @Test
    void soloSeDescarganArchivosDeRespaldoDeSuCarpeta(@TempDir Path dir) throws Exception {
        RespaldoService servicio = new RespaldoService(mock(DataSource.class), dir.toString(), 30);
        Path carpeta = Files.createDirectories(dir.resolve("respaldos"));
        Files.writeString(carpeta.resolve("respaldo-20261201-020000.sql.gz"), "x");

        assertTrue(servicio.archivo("respaldo-20261201-020000.sql.gz").isPresent());
        assertTrue(servicio.archivo("../application.properties").isEmpty());
        assertTrue(servicio.archivo("respaldo-20261201-020000.sql.gz/../../x").isEmpty());
        assertEquals(1, servicio.listar().size());
    }
}
