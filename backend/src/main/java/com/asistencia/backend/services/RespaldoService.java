package com.asistencia.backend.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

/**
 * Respaldo automático de toda la base de datos (MySQL): un archivo .sql.gz por día en
 * {@code <archivos.dir>/respaldos}, que se restaura importándolo en phpMyAdmin. Se conservan los últimos
 * {@code respaldo.conservar} archivos. El administrador también puede generarlos y descargarlos desde el
 * panel, para guardar una copia fuera del servidor (si el servidor se pierde, se pierden sus archivos).
 * Solo lee la base de datos: nunca la modifica.
 */
@Service
public class RespaldoService {

    private static final Logger log = LoggerFactory.getLogger(RespaldoService.class);
    private static final DateTimeFormatter FORMATO_NOMBRE = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Pattern NOMBRE_VALIDO = Pattern.compile("^respaldo-\\d{8}-\\d{6}\\.sql\\.gz$");
    private static final int FILAS_POR_INSERT = 200;

    public record Respaldo(String nombre, long bytes, LocalDateTime fecha) {}

    private final DataSource dataSource;
    private final Path carpeta;
    private final int conservar;

    public RespaldoService(DataSource dataSource,
                           @Value("${archivos.dir:./archivos}") String archivosDir,
                           @Value("${respaldo.conservar:30}") int conservar) {
        this.dataSource = dataSource;
        this.carpeta = Paths.get(archivosDir, "respaldos").toAbsolutePath().normalize();
        this.conservar = Math.max(1, conservar);
    }

    // Todos los días a las 2:00 a. m. (hora de Lima), cuando nadie marca
    @Scheduled(cron = "${respaldo.cron:0 0 2 * * ?}")
    public void respaldoProgramado() {
        try {
            Respaldo r = generar();
            log.info("Respaldo automático generado: {} ({} KB)", r.nombre(), r.bytes() / 1024);
        } catch (Exception e) {
            log.error("No se pudo generar el respaldo automático de la base de datos", e);
        }
    }

    /** Genera un respaldo ahora y borra los más antiguos que excedan el límite. */
    public synchronized Respaldo generar() throws IOException, SQLException {
        Files.createDirectories(carpeta);
        String nombre = "respaldo-" + LocalDateTime.now().format(FORMATO_NOMBRE) + ".sql.gz";
        Path destino = carpeta.resolve(nombre);
        Path temporal = carpeta.resolve(nombre + ".parcial");
        try (Writer out = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(temporal)), StandardCharsets.UTF_8);
             Connection conexion = dataSource.getConnection()) {
            volcar(conexion, out);
        } catch (IOException | SQLException e) {
            Files.deleteIfExists(temporal);
            throw e;
        }
        // Solo se publica completo: un respaldo a medias nunca aparece en la lista
        Files.move(temporal, destino);
        borrarAntiguos();
        return describir(destino);
    }

    public List<Respaldo> listar() throws IOException {
        if (!Files.isDirectory(carpeta)) return List.of();
        try (Stream<Path> archivos = Files.list(carpeta)) {
            List<Respaldo> lista = new ArrayList<>();
            for (Path p : archivos.filter(p -> NOMBRE_VALIDO.matcher(p.getFileName().toString()).matches()).toList()) {
                lista.add(describir(p));
            }
            lista.sort(Comparator.comparing(Respaldo::nombre).reversed());
            return lista;
        }
    }

    /** Archivo de un respaldo para descargarlo; vacío si el nombre no es válido o no existe. */
    public Optional<Path> archivo(String nombre) {
        if (nombre == null || !NOMBRE_VALIDO.matcher(nombre).matches()) return Optional.empty();
        Path p = carpeta.resolve(nombre).normalize();
        return p.startsWith(carpeta) && Files.isRegularFile(p) ? Optional.of(p) : Optional.empty();
    }

    private void borrarAntiguos() throws IOException {
        List<Respaldo> todos = listar();
        for (Respaldo viejo : todos.subList(Math.min(conservar, todos.size()), todos.size())) {
            Files.deleteIfExists(carpeta.resolve(viejo.nombre()));
        }
    }

    private static Respaldo describir(Path p) throws IOException {
        Instant modificado = Files.getLastModifiedTime(p).toInstant();
        return new Respaldo(p.getFileName().toString(), Files.size(p), LocalDateTime.ofInstant(modificado, ZoneId.systemDefault()));
    }

    // ---------- Volcado SQL ----------

    private static void volcar(Connection conexion, Writer out) throws SQLException, IOException {
        out.write("-- Respaldo de la base de datos del Sistema de Control de Asistencia\n");
        out.write("-- Generado: " + LocalDateTime.now() + "\n");
        out.write("-- Para restaurar: phpMyAdmin > base de datos vacía > Importar > este archivo (.sql.gz)\n\n");
        out.write("SET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\n\n");
        for (String tabla : tablas(conexion)) {
            volcarTabla(conexion, tabla, out);
        }
        out.write("SET FOREIGN_KEY_CHECKS=1;\n");
    }

    private static List<String> tablas(Connection conexion) throws SQLException {
        List<String> tablas = new ArrayList<>();
        try (Statement st = conexion.createStatement();
             ResultSet rs = st.executeQuery("SHOW FULL TABLES WHERE Table_type = 'BASE TABLE'")) {
            while (rs.next()) tablas.add(rs.getString(1));
        }
        return tablas;
    }

    private static void volcarTabla(Connection conexion, String tabla, Writer out) throws SQLException, IOException {
        String nombre = "`" + tabla.replace("`", "``") + "`";
        try (Statement st = conexion.createStatement(); ResultSet rs = st.executeQuery("SHOW CREATE TABLE " + nombre)) {
            if (rs.next()) {
                out.write("-- Tabla " + nombre + "\n");
                out.write("DROP TABLE IF EXISTS " + nombre + ";\n");
                out.write(rs.getString(2) + ";\n\n");
            }
        }
        // Lectura por partes (sin cargar toda la tabla en memoria)
        try (Statement st = conexion.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            st.setFetchSize(Integer.MIN_VALUE);
            try (ResultSet rs = st.executeQuery("SELECT * FROM " + nombre)) {
                ResultSetMetaData meta = rs.getMetaData();
                int columnas = meta.getColumnCount();
                int enLote = 0;
                while (rs.next()) {
                    out.write(enLote == 0 ? "INSERT INTO " + nombre + " VALUES\n(" : ",\n(");
                    for (int i = 1; i <= columnas; i++) {
                        if (i > 1) out.write(',');
                        out.write(valorSql(rs, i, meta.getColumnType(i)));
                    }
                    out.write(')');
                    if (++enLote == FILAS_POR_INSERT) {
                        out.write(";\n");
                        enLote = 0;
                    }
                }
                if (enLote > 0) out.write(";\n");
                out.write("\n");
            }
        }
    }

    private static String valorSql(ResultSet rs, int i, int tipo) throws SQLException {
        switch (tipo) {
            case Types.BIT, Types.BOOLEAN -> {
                Object v = rs.getObject(i);
                if (v == null) return "NULL";
                if (v instanceof Boolean b) return b ? "1" : "0";
                if (v instanceof byte[] bytes) return "X'" + HexFormat.of().formatHex(bytes) + "'";
                return v.toString();
            }
            case Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY, Types.BLOB -> {
                byte[] bytes = rs.getBytes(i);
                return bytes == null ? "NULL" : "X'" + HexFormat.of().formatHex(bytes) + "'";
            }
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT, Types.DECIMAL, Types.NUMERIC,
                 Types.FLOAT, Types.REAL, Types.DOUBLE -> {
                String v = rs.getString(i);
                return v == null ? "NULL" : v;
            }
            default -> {
                return texto(rs.getString(i));
            }
        }
    }

    /** Texto entre comillas simples con los caracteres especiales de MySQL escapados. */
    static String texto(String v) {
        if (v == null) return "NULL";
        StringBuilder sb = new StringBuilder(v.length() + 2).append('\'');
        for (char c : v.toCharArray()) {
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '\'' -> sb.append("\\'");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\0' -> sb.append("\\0");
                case '\u001A' -> sb.append("\\Z");
                default -> sb.append(c);
            }
        }
        return sb.append('\'').toString();
    }
}
