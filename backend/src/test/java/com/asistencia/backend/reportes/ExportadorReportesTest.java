package com.asistencia.backend.reportes;

import com.asistencia.backend.payload.response.ReporteTareoDTO;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFSheet;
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
    void excelSaleBloqueadoContraModificaciones() throws Exception {
        byte[] archivo = ExportadorReportes.excel("Reporte de prueba", "Sede: Todas", encabezados, filas);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            XSSFSheet hoja = wb.getSheetAt(0);
            assertTrue(hoja.isSheetLocked(), "la hoja debe estar protegida");
            assertTrue(wb.isStructureLocked(), "no se deben poder agregar ni borrar hojas");
            assertTrue(hoja.getRow(6).getCell(2).getCellStyle().getLocked(), "las celdas de datos deben estar bloqueadas");
            assertFalse(hoja.validateSheetPassword(""), "no debe desbloquearse sin contraseña");
            assertFalse(hoja.validateSheetPassword("admin123"));
        }
    }

    @Test
    void cadaExcelUsaUnaClaveDistinta() throws Exception {
        byte[] a = ExportadorReportes.excel("A", "Sede: Todas", encabezados, filas);
        byte[] b = ExportadorReportes.excel("A", "Sede: Todas", encabezados, filas);

        try (XSSFWorkbook wa = new XSSFWorkbook(new ByteArrayInputStream(a));
             XSSFWorkbook wbb = new XSSFWorkbook(new ByteArrayInputStream(b))) {
            String hashA = wa.getSheetAt(0).getCTWorksheet().getSheetProtection().getHashValue().toString();
            String hashB = wbb.getSheetAt(0).getCTWorksheet().getSheetProtection().getHashValue().toString();
            assertNotEquals(hashA, hashB);
        }
    }

    @Test
    void pdfEsUnDocumentoValido() {
        byte[] archivo = ExportadorReportes.pdf("Reporte de prueba", "Sede: Todas", encabezados, filas);
        assertTrue(archivo.length > 500);
        assertEquals("%PDF", new String(archivo, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void formatoTareoTieneHojasPlanillaYRhConGrillaDeDias() throws Exception {
        ReporteTareoDTO ana = new ReporteTareoDTO();
        ana.setDni("12345678");
        ana.setApellidos("Gonzales Ramírez");
        ana.setNombres("Iris");
        ana.setRegimenPensionario("PROFUTURO");
        ana.setDias(new java.util.ArrayList<>(java.util.Collections.nCopies(30, "2")));
        ana.getDias().set(0, "F");
        ana.getDias().set(1, "1");
        ana.getDias().set(2, "V");
        ana.setDiasLaborados(1);
        ana.setObservacion("Carta de renuncia");
        ReporteTareoDTO luis = new ReporteTareoDTO();
        luis.setApellidos("Macedo");
        luis.setNumeroCuenta("00219117904520003554");
        luis.setDias(List.of());
        java.time.YearMonth noviembre = java.time.YearMonth.of(2026, 11);

        byte[] archivo = ExportadorReportes.excelFormatoTareo(noviembre, "MES DE NOVIEMBRE DEL 2026", "SEDE: TODAS",
                List.of(ana), List.of(luis), java.util.Set.of(noviembre.atDay(1)));

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            XSSFSheet planilla = wb.getSheet("PLANILLA");
            XSSFSheet rh = wb.getSheet("RH");
            assertNotNull(planilla);
            assertNotNull(rh);
            assertTrue(planilla.getRow(1).getCell(0).getStringCellValue().contains("PRESTIGE SERVICE S.A."));
            // Fila de datos: apellidos separados, régimen, días con su código y días laborados
            var fila = planilla.getRow(6);
            assertEquals("Gonzales", fila.getCell(2).getStringCellValue());
            assertEquals("Ramírez", fila.getCell(3).getStringCellValue());
            assertEquals("PROFUTURO", fila.getCell(7).getStringCellValue());
            assertEquals("F", fila.getCell(8).getStringCellValue());
            assertEquals(1.0, fila.getCell(9).getNumericCellValue());
            assertEquals("V", fila.getCell(10).getStringCellValue());
            assertEquals(1.0, fila.getCell(8 + 30).getNumericCellValue(), "días laborados");
            assertEquals("Carta de renuncia", fila.getCell(8 + 31).getStringCellValue());
            // Feriado (día 1) con encabezado amarillo
            assertEquals(org.apache.poi.ss.usermodel.IndexedColors.YELLOW.getIndex(),
                    planilla.getRow(4).getCell(8).getCellStyle().getFillForegroundColor());
            // La hoja RH muestra el número de cuenta en lugar del régimen pensionario
            assertEquals("N° CUENTA", rh.getRow(4).getCell(7).getStringCellValue());
            assertEquals("00219117904520003554", rh.getRow(6).getCell(7).getStringCellValue());
            assertTrue(planilla.isSheetLocked() && rh.isSheetLocked());
        }
    }

    @Test
    void pdfSinFilasNoFalla() {
        byte[] archivo = ExportadorReportes.pdf("Vacío", "Sede: Todas", encabezados, List.of());
        assertEquals("%PDF", new String(archivo, 0, 4, StandardCharsets.US_ASCII));
    }
}
