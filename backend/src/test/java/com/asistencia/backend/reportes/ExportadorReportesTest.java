package com.asistencia.backend.reportes;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// RF21: los reportes se exportan como archivos Excel y PDF válidos
class ExportadorReportesTest {

    private final List<String> encabezados = List.of("DNI", "Trabajador", "Faltas", "Hrs Reales");
    private final List<List<Object>> filas = List.of(
            List.of("12345678", "Pérez, Juan", 2, 150.5),
            List.of("87654321", "Ñique, María", 0, 160.0));

    @Test
    void excelContieneEncabezadosYValoresNumericos() throws Exception {
        byte[] archivo = ExportadorReportes.excel("Reporte de prueba", "Sede: Todas", encabezados, filas);

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            Sheet hoja = wb.getSheetAt(0);
            assertEquals("Reporte de prueba", hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("DNI", hoja.getRow(5).getCell(0).getStringCellValue());
            assertEquals("Ñique, María", hoja.getRow(7).getCell(1).getStringCellValue());
            assertEquals(2.0, hoja.getRow(6).getCell(2).getNumericCellValue());
            assertEquals(150.5, hoja.getRow(6).getCell(3).getNumericCellValue());
        }
    }

    @Test
    void pdfEsUnDocumentoValido() {
        byte[] archivo = ExportadorReportes.pdf("Reporte de prueba", "Sede: Todas", encabezados, filas);
        assertTrue(archivo.length > 500);
        assertEquals("%PDF", new String(archivo, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void pdfSinFilasNoFalla() {
        byte[] archivo = ExportadorReportes.pdf("Vacío", "Sede: Todas", encabezados, List.of());
        assertEquals("%PDF", new String(archivo, 0, 4, StandardCharsets.US_ASCII));
    }
}
