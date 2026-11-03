package com.asistencia.backend.reportes;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.poifs.crypt.HashAlgorithm;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;

/**
 * RF21: Genera los reportes en formato Excel (.xlsx) y PDF a partir de una tabla genérica
 * (título, subtítulo con los filtros aplicados, encabezados y filas). Los valores numéricos
 * (Number) se escriben como números en Excel para que se puedan sumar.
 *
 * El Excel sale bloqueado contra modificaciones: la hoja y la estructura del libro se protegen
 * con una contraseña aleatoria que no se guarda en ningún lado, así que nadie puede desbloquearlo
 * desde Excel. El dato oficial siempre es el del sistema.
 */
public final class ExportadorReportes {

    private static final String EMPRESA = "Prestige Service S.A. - Sistema de Control de Asistencia";
    private static final DateTimeFormatter FORMATO_GENERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color COLOR_ENCABEZADO = new Color(30, 41, 59);
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private ExportadorReportes() {
    }

    public static byte[] excel(String titulo, String subtitulo, List<String> encabezados, List<List<Object>> filas) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet hoja = wb.createSheet("Reporte");

            Font fuenteTitulo = wb.createFont();
            fuenteTitulo.setBold(true);
            fuenteTitulo.setFontHeightInPoints((short) 14);
            CellStyle estiloTitulo = wb.createCellStyle();
            estiloTitulo.setFont(fuenteTitulo);

            Font fuenteEncabezado = wb.createFont();
            fuenteEncabezado.setBold(true);
            fuenteEncabezado.setColor(IndexedColors.WHITE.getIndex());
            CellStyle estiloEncabezado = wb.createCellStyle();
            estiloEncabezado.setFont(fuenteEncabezado);
            estiloEncabezado.setFillForegroundColor(IndexedColors.GREY_80_PERCENT.getIndex());
            estiloEncabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            estiloEncabezado.setAlignment(HorizontalAlignment.CENTER);
            bordes(estiloEncabezado);

            CellStyle estiloTexto = wb.createCellStyle();
            bordes(estiloTexto);
            CellStyle estiloDecimal = wb.createCellStyle();
            estiloDecimal.setDataFormat(wb.createDataFormat().getFormat("0.00"));
            bordes(estiloDecimal);
            CellStyle estiloEntero = wb.createCellStyle();
            estiloEntero.setDataFormat(wb.createDataFormat().getFormat("0"));
            bordes(estiloEntero);

            int r = 0;
            Cell celdaTitulo = hoja.createRow(r++).createCell(0);
            celdaTitulo.setCellValue(titulo);
            celdaTitulo.setCellStyle(estiloTitulo);
            hoja.createRow(r++).createCell(0).setCellValue(EMPRESA);
            hoja.createRow(r++).createCell(0).setCellValue(subtitulo);
            hoja.createRow(r++).createCell(0).setCellValue("Generado: " + LocalDateTime.now().format(FORMATO_GENERADO));
            hoja.addMergedRegion(new CellRangeAddress(0, 0, 0, Math.max(encabezados.size() - 1, 1)));
            r++;

            Row filaEncabezado = hoja.createRow(r++);
            for (int c = 0; c < encabezados.size(); c++) {
                Cell cell = filaEncabezado.createCell(c);
                cell.setCellValue(encabezados.get(c));
                cell.setCellStyle(estiloEncabezado);
            }

            for (List<Object> fila : filas) {
                Row row = hoja.createRow(r++);
                for (int c = 0; c < fila.size(); c++) {
                    Cell cell = row.createCell(c);
                    Object valor = fila.get(c);
                    if (valor instanceof Double || valor instanceof Float) {
                        cell.setCellValue(((Number) valor).doubleValue());
                        cell.setCellStyle(estiloDecimal);
                    } else if (valor instanceof Number n) {
                        cell.setCellValue(n.doubleValue());
                        cell.setCellStyle(estiloEntero);
                    } else {
                        cell.setCellValue(valor == null ? "" : valor.toString());
                        cell.setCellStyle(estiloTexto);
                    }
                }
            }

            for (int c = 0; c < encabezados.size(); c++) {
                try {
                    hoja.autoSizeColumn(c);
                } catch (RuntimeException | Error e) {
                    // Servidor sin fuentes instaladas (headless): ancho fijo
                    hoja.setColumnWidth(c, 18 * 256);
                }
            }
            hoja.createFreezePane(0, 6);

            bloquear(wb, hoja);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el archivo Excel", e);
        }
    }

    public static byte[] pdf(String titulo, String subtitulo, List<String> encabezados, List<List<Object>> filas) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 24, 24, 28, 28);
        PdfWriter.getInstance(doc, out);
        doc.open();

        com.lowagie.text.Font fTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
        com.lowagie.text.Font fNormal = FontFactory.getFont(FontFactory.HELVETICA, 9);
        com.lowagie.text.Font fEncabezado = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
        com.lowagie.text.Font fCelda = FontFactory.getFont(FontFactory.HELVETICA, 8);

        doc.add(new Paragraph(titulo, fTitulo));
        doc.add(new Paragraph(EMPRESA, fNormal));
        doc.add(new Paragraph(subtitulo, fNormal));
        Paragraph generado = new Paragraph("Generado: " + LocalDateTime.now().format(FORMATO_GENERADO), fNormal);
        generado.setSpacingAfter(10);
        doc.add(generado);

        PdfPTable tabla = new PdfPTable(encabezados.size());
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        for (String encabezado : encabezados) {
            PdfPCell cell = new PdfPCell(new Phrase(encabezado, fEncabezado));
            cell.setBackgroundColor(COLOR_ENCABEZADO);
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setPadding(4);
            tabla.addCell(cell);
        }

        boolean alterna = false;
        for (List<Object> fila : filas) {
            for (Object valor : fila) {
                String texto = valor instanceof Double d ? String.format(java.util.Locale.US, "%.2f", d)
                        : (valor == null ? "" : valor.toString());
                PdfPCell cell = new PdfPCell(new Phrase(texto, fCelda));
                cell.setPadding(3);
                cell.setHorizontalAlignment(valor instanceof Number ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                if (alterna) cell.setBackgroundColor(new Color(241, 245, 249));
                tabla.addCell(cell);
            }
            alterna = !alterna;
        }
        if (filas.isEmpty()) {
            PdfPCell vacio = new PdfPCell(new Phrase("Sin registros para los filtros seleccionados.", fCelda));
            vacio.setColspan(encabezados.size());
            vacio.setHorizontalAlignment(Element.ALIGN_CENTER);
            vacio.setPadding(8);
            tabla.addCell(vacio);
        }

        doc.add(tabla);
        doc.close();
        return out.toByteArray();
    }

    // Impide editar celdas, filas, columnas y formato, y también agregar, borrar o renombrar hojas
    private static void bloquear(XSSFWorkbook wb, XSSFSheet hoja) {
        String clave = claveAleatoria();
        hoja.setSheetPassword(clave, HashAlgorithm.sha512);
        hoja.enableLocking();
        wb.setWorkbookPassword(clave, HashAlgorithm.sha512);
        wb.lockStructure();
    }

    private static String claveAleatoria() {
        byte[] bytes = new byte[24];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static void bordes(CellStyle estilo) {
        estilo.setBorderTop(BorderStyle.THIN);
        estilo.setBorderBottom(BorderStyle.THIN);
        estilo.setBorderLeft(BorderStyle.THIN);
        estilo.setBorderRight(BorderStyle.THIN);
    }
}
