package com.asistencia.backend.reportes;

import com.asistencia.backend.payload.response.ReporteTareoDTO;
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

    // Nombre de la empresa en todos los reportes (un solo lugar)
    public static final String EMPRESA_NOMBRE = "Prestige Service S.A.";
    private static final String EMPRESA = EMPRESA_NOMBRE + " - Sistema de Control de Asistencia";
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

    private static final String[] LETRAS_DIA = {"L", "M", "M", "J", "V", "S", "D"};

    /**
     * Formato tareo de RR. HH.: una fila por trabajador y una columna por día del mes con su código
     * (1 laboró, 2 descanso, 0 falta, V, CITT, DM, LS, F, J). Hoja PLANILLA y hoja RH.
     */
    public static byte[] excelFormatoTareo(java.time.YearMonth mes, String periodo, String lugar,
                                           List<ReporteTareoDTO> planilla, List<ReporteTareoDTO> rh,
                                           java.util.Set<java.time.LocalDate> feriados) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            EstilosTareo e = new EstilosTareo(wb);
            String empresa = EMPRESA_NOMBRE.toUpperCase();
            hojaTareo(wb, e, "PLANILLA", "TAREO PLANILLA - " + empresa + " - " + lugar + " - " + periodo, mes, planilla, false, feriados);
            hojaTareo(wb, e, "RH", "TAREO RH - " + empresa + " - " + lugar + " - " + periodo, mes, rh, true, feriados);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el formato de tareo", ex);
        }
    }

    private static void hojaTareo(XSSFWorkbook wb, EstilosTareo e, String nombreHoja, String titulo,
                                  java.time.YearMonth mes, List<ReporteTareoDTO> filas, boolean esRh,
                                  java.util.Set<java.time.LocalDate> feriados) {
        XSSFSheet hoja = wb.createSheet(nombreHoja);
        int nDias = mes.lengthOfMonth();
        // Columnas: N°, DNI, Ap. paterno, Ap. materno, Nombres, F. ingreso, Banco, Rég. pensión / N° cuenta, días..., Días lab., Obs.
        int colDia0 = 8;
        int colLab = colDia0 + nDias;
        int colObs = colLab + 1;

        Row filaTitulo = hoja.createRow(1);
        filaTitulo.setHeightInPoints(30);
        Cell celdaTitulo = filaTitulo.createCell(0);
        celdaTitulo.setCellValue(titulo);
        celdaTitulo.setCellStyle(e.titulo);
        hoja.addMergedRegion(new CellRangeAddress(1, 1, 0, colObs));
        hoja.createRow(2).createCell(0).setCellValue("Generado: " + LocalDateTime.now().format(FORMATO_GENERADO));

        int r1 = 4, r2 = 5;
        Row h1 = hoja.createRow(r1);
        Row h2 = hoja.createRow(r2);
        String[] fijos = {"N°", "DNI", "APELLIDOS", "", "NOMBRES", "FECHA DE INGRESO", "BANCO",
                esRh ? "N° CUENTA" : "RÉG. PENSIÓN"};
        for (int c = 0; c < fijos.length; c++) {
            celda(h1, c, fijos[c], e.encabezado);
            celda(h2, c, "", e.encabezado);
        }
        hoja.addMergedRegion(new CellRangeAddress(r1, r2, 2, 3));
        for (int c : new int[]{0, 1, 4, 5, 6, 7}) {
            hoja.addMergedRegion(new CellRangeAddress(r1, r2, c, c));
        }
        for (int d = 1; d <= nDias; d++) {
            java.time.DayOfWeek dow = mes.atDay(d).getDayOfWeek();
            // Feriado en amarillo (como en el formato de RR. HH.), domingo en gris
            CellStyle st = feriados.contains(mes.atDay(d)) ? e.encabezadoFeriado
                    : dow == java.time.DayOfWeek.SUNDAY ? e.encabezadoDomingo : e.encabezado;
            celda(h1, colDia0 + d - 1, LETRAS_DIA[dow.getValue() - 1], st);
            Cell num = h2.createCell(colDia0 + d - 1);
            num.setCellValue(d);
            num.setCellStyle(st);
        }
        celda(h1, colLab, "DÍAS LABORADOS", e.encabezado);
        celda(h2, colLab, "", e.encabezado);
        celda(h1, colObs, "OBSERVACIONES", e.encabezado);
        celda(h2, colObs, "", e.encabezado);
        hoja.addMergedRegion(new CellRangeAddress(r1, r2, colLab, colLab));
        hoja.addMergedRegion(new CellRangeAddress(r1, r2, colObs, colObs));

        int r = r2 + 1;
        int n = 1;
        for (ReporteTareoDTO t : filas) {
            Row row = hoja.createRow(r++);
            Cell cn = row.createCell(0);
            cn.setCellValue(n++);
            cn.setCellStyle(e.centro);
            celda(row, 1, texto(t.getDni()), e.centro);
            String[] ap = separarApellidos(t.getApellidos());
            celda(row, 2, ap[0], e.texto);
            celda(row, 3, ap[1], e.texto);
            celda(row, 4, texto(t.getNombres()), e.texto);
            Cell fi = row.createCell(5);
            if (t.getFechaIngreso() != null) {
                fi.setCellValue(t.getFechaIngreso());
                fi.setCellStyle(e.fecha);
            } else {
                fi.setCellStyle(e.centro);
            }
            celda(row, 6, texto(t.getBanco()), e.texto);
            celda(row, 7, texto(esRh ? t.getNumeroCuenta() : t.getRegimenPensionario()), e.texto);
            List<String> dias = t.getDias();
            for (int d = 0; d < nDias; d++) {
                String codigo = dias != null && d < dias.size() ? dias.get(d) : "";
                Cell c = row.createCell(colDia0 + d);
                if (codigo.matches("[0-2]")) {
                    c.setCellValue(Integer.parseInt(codigo));
                } else {
                    c.setCellValue(codigo);
                }
                c.setCellStyle(e.estiloCodigo(codigo));
            }
            Cell lab = row.createCell(colLab);
            lab.setCellValue(t.getDiasLaborados());
            lab.setCellStyle(e.centroNegrita);
            celda(row, colObs, texto(t.getObservacion()), e.texto);
        }
        if (filas.isEmpty()) {
            Row row = hoja.createRow(r++);
            celda(row, 0, "Sin trabajadores con contrato " + nombreHoja + " para los filtros seleccionados.", e.texto);
            hoja.addMergedRegion(new CellRangeAddress(row.getRowNum(), row.getRowNum(), 0, colObs));
        }

        // Leyenda
        r += 2;
        Row ley = hoja.createRow(r++);
        celda(ley, 1, "LEYENDA:", e.negrita);
        String[][] leyenda = {
                {"1", "DÍA LABORADO"}, {"2", "DESCANSO"}, {"0", "FALTA"}, {"V", "VACACIONES"},
                {"CITT", "CERTIFICADO DE INCAPACIDAD TEMPORAL"}, {"DM", "DESCANSO MÉDICO"},
                {"LS", "LICENCIA SIN GOCE DE HABER"}, {"F", "FERIADO GOZADO"}, {"J", "JUSTIFICADO (OTRO MOTIVO)"}};
        for (String[] item : leyenda) {
            Row row = hoja.createRow(r++);
            celda(row, 1, item[0], e.estiloCodigo(item[0]));
            celda(row, 2, item[1], e.texto);
            hoja.addMergedRegion(new CellRangeAddress(row.getRowNum(), row.getRowNum(), 2, 4));
        }

        hoja.setColumnWidth(0, 5 * 256);
        hoja.setColumnWidth(1, 11 * 256);
        hoja.setColumnWidth(2, 15 * 256);
        hoja.setColumnWidth(3, 15 * 256);
        hoja.setColumnWidth(4, 24 * 256);
        hoja.setColumnWidth(5, 12 * 256);
        hoja.setColumnWidth(6, 14 * 256);
        hoja.setColumnWidth(7, esRh ? 26 * 256 : 14 * 256);
        for (int d = 0; d < nDias; d++) hoja.setColumnWidth(colDia0 + d, 5 * 256);
        hoja.setColumnWidth(colLab, 11 * 256);
        hoja.setColumnWidth(colObs, 50 * 256);
        h1.setHeightInPoints(18);
        hoja.createFreezePane(5, r2 + 1);
        hoja.getPrintSetup().setLandscape(true);
        hoja.setFitToPage(true);
        hoja.getPrintSetup().setFitWidth((short) 1);
        hoja.getPrintSetup().setFitHeight((short) 0);

        bloquear(wb, hoja);
    }

    // "GONZALES RAMIREZ" -> ["GONZALES", "RAMIREZ"]; el segundo apellido puede ser compuesto
    private static String[] separarApellidos(String apellidos) {
        String a = texto(apellidos).trim().replaceAll("\\s+", " ");
        int i = a.indexOf(' ');
        return i < 0 ? new String[]{a, ""} : new String[]{a.substring(0, i), a.substring(i + 1)};
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    private static void celda(Row row, int col, String valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static final class EstilosTareo {
        final CellStyle titulo, encabezado, encabezadoDomingo, encabezadoFeriado, texto, centro, centroNegrita, negrita, fecha;
        private final java.util.Map<String, CellStyle> codigos = new java.util.HashMap<>();
        private final XSSFWorkbook wb;

        EstilosTareo(XSSFWorkbook wb) {
            this.wb = wb;
            Font fTitulo = wb.createFont();
            fTitulo.setBold(true);
            fTitulo.setFontHeightInPoints((short) 13);
            titulo = wb.createCellStyle();
            titulo.setFont(fTitulo);
            titulo.setAlignment(HorizontalAlignment.CENTER);
            titulo.setVerticalAlignment(VerticalAlignment.CENTER);

            Font fEnc = wb.createFont();
            fEnc.setBold(true);
            fEnc.setFontHeightInPoints((short) 9);
            encabezado = wb.createCellStyle();
            encabezado.setFont(fEnc);
            encabezado.setAlignment(HorizontalAlignment.CENTER);
            encabezado.setVerticalAlignment(VerticalAlignment.CENTER);
            encabezado.setWrapText(true);
            encabezado.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            encabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            bordes(encabezado);
            encabezadoDomingo = wb.createCellStyle();
            encabezadoDomingo.cloneStyleFrom(encabezado);
            encabezadoDomingo.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());
            encabezadoFeriado = wb.createCellStyle();
            encabezadoFeriado.cloneStyleFrom(encabezado);
            encabezadoFeriado.setFillForegroundColor(IndexedColors.YELLOW.getIndex());

            texto = wb.createCellStyle();
            texto.setVerticalAlignment(VerticalAlignment.CENTER);
            bordes(texto);
            centro = wb.createCellStyle();
            centro.cloneStyleFrom(texto);
            centro.setAlignment(HorizontalAlignment.CENTER);
            Font fNeg = wb.createFont();
            fNeg.setBold(true);
            centroNegrita = wb.createCellStyle();
            centroNegrita.cloneStyleFrom(centro);
            centroNegrita.setFont(fNeg);
            negrita = wb.createCellStyle();
            negrita.setFont(fNeg);
            fecha = wb.createCellStyle();
            fecha.cloneStyleFrom(centro);
            fecha.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy"));
        }

        // Color de fondo según el código del día, para leer el tareo de un vistazo
        CellStyle estiloCodigo(String codigo) {
            return codigos.computeIfAbsent(codigo == null ? "" : codigo, c -> {
                CellStyle st = wb.createCellStyle();
                st.cloneStyleFrom(centro);
                IndexedColors color = switch (c) {
                    case "0" -> IndexedColors.ROSE;
                    case "2" -> IndexedColors.GREY_25_PERCENT;
                    case "V" -> IndexedColors.LIGHT_GREEN;
                    case "DM", "CITT" -> IndexedColors.LIGHT_ORANGE;
                    case "LS" -> IndexedColors.LAVENDER;
                    case "F" -> IndexedColors.YELLOW;
                    case "J" -> IndexedColors.LIGHT_TURQUOISE;
                    default -> null;
                };
                if (color != null) {
                    st.setFillForegroundColor(color.getIndex());
                    st.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                }
                return st;
            });
        }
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
