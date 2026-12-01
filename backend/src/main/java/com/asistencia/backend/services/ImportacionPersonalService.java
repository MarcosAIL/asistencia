package com.asistencia.backend.services;

import com.asistencia.backend.models.Area;
import com.asistencia.backend.models.Categoria;
import com.asistencia.backend.models.Rol;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.reglas.ReglaJardineria;
import com.asistencia.backend.repository.AreaRepository;
import com.asistencia.backend.repository.CategoriaRepository;
import com.asistencia.backend.repository.RolRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Carga masiva de personal por Excel (RF01): plantilla descargable, exportación del personal actual para
 * editarlo en la PC y volver a subirlo, e importación con validación completa.
 * La importación es "todo o nada": si una sola fila tiene un error no se guarda nada y se informa cada fila.
 */
@Service
public class ImportacionPersonalService {

    public static final int MAX_FILAS = 1000;
    private static final String HOJA_PERSONAL = "Personal";
    private static final String HOJA_LISTAS = "Listas";

    private static final List<String> DIAS = List.of("LUNES", "MARTES", "MIERCOLES", "JUEVES", "VIERNES", "SABADO", "DOMINGO");
    private static final List<String> CONTRATOS = List.of("PLANILLA", "RH");
    private static final List<String> REGIMENES = List.of("ONP", "INTEGRA", "PRIMA", "PROFUTURO", "HABITAT");
    private static final List<String> ROLES = List.of("OPERARIO", "VOLANTE");

    // Columnas de la hoja "Personal", en el orden de la plantilla
    private static final String[] COLUMNAS = {
            "DNI*", "Nombres*", "Apellidos*", "Teléfono", "Usuario", "Contraseña", "Rol", "Categoría", "Sede", "Área",
            "Día de descanso", "Fecha de ingreso", "Tipo de contrato", "Banco", "N° de cuenta", "Régimen pensionario"
    };
    private static final int C_DNI = 0, C_NOMBRES = 1, C_APELLIDOS = 2, C_TELEFONO = 3, C_USUARIO = 4, C_PASSWORD = 5,
            C_ROL = 6, C_CATEGORIA = 7, C_SEDE = 8, C_AREA = 9, C_DESCANSO = 10, C_INGRESO = 11, C_CONTRATO = 12,
            C_BANCO = 13, C_CUENTA = 14, C_REGIMEN = 15;
    // Columnas que deben tratarse como texto (para no perder ceros iniciales ni pasar a notación científica)
    private static final Set<Integer> COLUMNAS_TEXTO = Set.of(C_DNI, C_TELEFONO, C_USUARIO, C_PASSWORD, C_CUENTA);

    private static final Map<String, Integer> ALIAS = new HashMap<>();
    static {
        for (int i = 0; i < COLUMNAS.length; i++) {
            ALIAS.put(clave(COLUMNAS[i]), i);
        }
        ALIAS.put("cuenta", C_CUENTA);
        ALIAS.put("descanso", C_DESCANSO);
        ALIAS.put("fechaingreso", C_INGRESO);
        ALIAS.put("contrato", C_CONTRATO);
        ALIAS.put("regimen", C_REGIMEN);
        ALIAS.put("password", C_PASSWORD);
        ALIAS.put("clave", C_PASSWORD);
        ALIAS.put("celular", C_TELEFONO);
        ALIAS.put("areadetrabajo", C_AREA);
    }

    public record ErrorFila(int fila, String mensaje) {}

    public record Resultado(boolean importado, int filasLeidas, int creados, int actualizados, List<ErrorFila> errores) {}

    private final UsuarioRepository usuarioRepository;
    private final AreaRepository areaRepository;
    private final CategoriaRepository categoriaRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder encoder;

    public ImportacionPersonalService(UsuarioRepository usuarioRepository, AreaRepository areaRepository,
                                      CategoriaRepository categoriaRepository, RolRepository rolRepository,
                                      PasswordEncoder encoder) {
        this.usuarioRepository = usuarioRepository;
        this.areaRepository = areaRepository;
        this.categoriaRepository = categoriaRepository;
        this.rolRepository = rolRepository;
        this.encoder = encoder;
    }

    // ------------------------------------------------------------------ Plantilla y exportación

    /** Excel vacío con las columnas, listas desplegables e instrucciones. */
    @Transactional(readOnly = true)
    public byte[] plantilla() {
        return construirLibro(List.of());
    }

    /** Excel con el personal actual (mismo formato): se edita en la PC y se vuelve a subir. */
    @Transactional(readOnly = true)
    public byte[] exportar() {
        List<Usuario> personal = usuarioRepository.findByEliminadoFalse().stream()
                .filter(u -> !esUsuarioDelSistema(u))
                .sorted(Comparator.comparing(Usuario::getApellidos, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Usuario::getNombres, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return construirLibro(personal);
    }

    private byte[] construirLibro(List<Usuario> personal) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet(HOJA_PERSONAL);
            Sheet instrucciones = libro.createSheet("Instrucciones");
            Sheet listas = libro.createSheet(HOJA_LISTAS);

            CellStyle estiloEncabezado = libro.createCellStyle();
            Font negrita = libro.createFont();
            negrita.setBold(true);
            negrita.setColor(IndexedColors.WHITE.getIndex());
            estiloEncabezado.setFont(negrita);
            estiloEncabezado.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            estiloEncabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            estiloEncabezado.setAlignment(HorizontalAlignment.CENTER);
            estiloEncabezado.setVerticalAlignment(VerticalAlignment.CENTER);
            estiloEncabezado.setWrapText(true);

            CellStyle estiloTexto = libro.createCellStyle();
            estiloTexto.setDataFormat(libro.createDataFormat().getFormat("@"));
            CellStyle estiloFecha = libro.createCellStyle();
            estiloFecha.setDataFormat(libro.createDataFormat().getFormat("dd/mm/yyyy"));

            Row encabezado = hoja.createRow(0);
            encabezado.setHeightInPoints(30);
            for (int i = 0; i < COLUMNAS.length; i++) {
                Cell c = encabezado.createCell(i);
                c.setCellValue(COLUMNAS[i]);
                c.setCellStyle(estiloEncabezado);
                hoja.setColumnWidth(i, (i == C_NOMBRES || i == C_APELLIDOS || i == C_AREA || i == C_CATEGORIA ? 26 : 18) * 256);
                if (COLUMNAS_TEXTO.contains(i)) {
                    hoja.setDefaultColumnStyle(i, estiloTexto);
                }
            }
            hoja.setDefaultColumnStyle(C_INGRESO, estiloFecha);
            hoja.createFreezePane(0, 1);

            int fila = 1;
            for (Usuario u : personal) {
                Row r = hoja.createRow(fila++);
                texto(r, C_DNI, u.getDni(), estiloTexto);
                texto(r, C_NOMBRES, u.getNombres(), null);
                texto(r, C_APELLIDOS, u.getApellidos(), null);
                texto(r, C_TELEFONO, u.getTelefono(), estiloTexto);
                texto(r, C_USUARIO, u.getUsername(), estiloTexto);
                // La contraseña nunca se exporta: vacío = no cambiarla
                texto(r, C_ROL, u.getRoles().stream().map(Rol::getNombre).map(n -> n.replace("ROLE_", ""))
                        .findFirst().orElse(""), null);
                texto(r, C_CATEGORIA, u.getCategoria() != null ? u.getCategoria().getNombre() : "", null);
                escribirAreas(r, u);
                texto(r, C_DESCANSO, u.getDiaDescanso(), null);
                if (u.getFechaIngreso() != null) {
                    Cell c = r.createCell(C_INGRESO);
                    c.setCellValue(java.sql.Date.valueOf(u.getFechaIngreso()));
                    c.setCellStyle(estiloFecha);
                }
                texto(r, C_CONTRATO, u.getTipoContrato(), null);
                texto(r, C_BANCO, u.getBanco(), null);
                texto(r, C_CUENTA, u.getNumeroCuenta(), estiloTexto);
                texto(r, C_REGIMEN, u.getRegimenPensionario(), null);
            }

            llenarListas(listas, libro);
            agregarValidaciones(hoja, listas);
            llenarInstrucciones(instrucciones, libro);

            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el Excel", e);
        }
    }

    private static void texto(Row fila, int columna, String valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellValue(valor == null ? "" : valor);
        if (estilo != null) {
            c.setCellStyle(estilo);
        }
    }

    // Sede y Área del trabajador; si tiene áreas de varias sedes se escribe "Sede: Área" en cada una
    private void escribirAreas(Row fila, Usuario u) {
        List<Area> areas = u.getAreas() == null ? List.of() : u.getAreas().stream()
                .sorted(Comparator.comparing(Area::getNombre, String.CASE_INSENSITIVE_ORDER)).toList();
        if (areas.isEmpty()) {
            return;
        }
        Set<Long> sedes = areas.stream().map(a -> a.getSede().getId()).collect(Collectors.toSet());
        if (sedes.size() == 1) {
            texto(fila, C_SEDE, areas.get(0).getSede().getNombre(), null);
            texto(fila, C_AREA, areas.stream().map(Area::getNombre).collect(Collectors.joining("; ")), null);
        } else {
            texto(fila, C_AREA, areas.stream().map(a -> a.getSede().getNombre() + ": " + a.getNombre())
                    .collect(Collectors.joining("; ")), null);
        }
    }

    private void llenarListas(Sheet listas, Workbook libro) {
        CellStyle negrita = libro.createCellStyle();
        Font f = libro.createFont();
        f.setBold(true);
        negrita.setFont(f);
        String[] titulos = {"Categorías", "Sedes", "Áreas (Sede: Área)", "Roles", "Días de descanso", "Tipos de contrato", "Regímenes"};
        Row cab = listas.createRow(0);
        for (int i = 0; i < titulos.length; i++) {
            Cell c = cab.createCell(i);
            c.setCellValue(titulos[i]);
            c.setCellStyle(negrita);
            listas.setColumnWidth(i, 28 * 256);
        }
        escribirColumna(listas, 0, categoriaRepository.findAll().stream().map(Categoria::getNombre).sorted().toList());
        List<Area> areas = areaRepository.findAll();
        escribirColumna(listas, 1, areas.stream().map(a -> a.getSede().getNombre()).distinct().sorted().toList());
        escribirColumna(listas, 2, areas.stream().map(a -> a.getSede().getNombre() + ": " + a.getNombre()).sorted().toList());
        escribirColumna(listas, 3, ROLES);
        escribirColumna(listas, 4, DIAS);
        escribirColumna(listas, 5, CONTRATOS);
        escribirColumna(listas, 6, REGIMENES);
    }

    private static void escribirColumna(Sheet hoja, int columna, List<String> valores) {
        int fila = 1;
        for (String v : valores) {
            Row r = hoja.getRow(fila) != null ? hoja.getRow(fila) : hoja.createRow(fila);
            r.createCell(columna).setCellValue(v);
            fila++;
        }
    }

    // Listas desplegables en la hoja Personal (en Excel: elegir en lugar de escribir)
    private void agregarValidaciones(Sheet hoja, Sheet listas) {
        DataValidationHelper h = hoja.getDataValidationHelper();
        agregarLista(hoja, h, C_ROL, h.createExplicitListConstraint(ROLES.toArray(String[]::new)));
        agregarLista(hoja, h, C_DESCANSO, h.createExplicitListConstraint(DIAS.toArray(String[]::new)));
        agregarLista(hoja, h, C_CONTRATO, h.createExplicitListConstraint(CONTRATOS.toArray(String[]::new)));
        agregarLista(hoja, h, C_REGIMEN, h.createExplicitListConstraint(REGIMENES.toArray(String[]::new)));
        int nCategorias = Math.max(2, (int) categoriaRepository.count() + 1);
        agregarLista(hoja, h, C_CATEGORIA, h.createFormulaListConstraint(HOJA_LISTAS + "!$A$2:$A$" + nCategorias));
        int nSedes = Math.max(2, (int) areaRepository.findAll().stream().map(a -> a.getSede().getId()).distinct().count() + 1);
        agregarLista(hoja, h, C_SEDE, h.createFormulaListConstraint(HOJA_LISTAS + "!$B$2:$B$" + nSedes));
    }

    private static void agregarLista(Sheet hoja, DataValidationHelper h, int columna, DataValidationConstraint restriccion) {
        DataValidation v = h.createValidation(restriccion, new CellRangeAddressList(1, MAX_FILAS + 1, columna, columna));
        v.setShowErrorBox(false); // sugiere, pero la validación real la hace el sistema al importar
        hoja.addValidationData(v);
    }

    private void llenarInstrucciones(Sheet hoja, Workbook libro) {
        CellStyle titulo = libro.createCellStyle();
        Font f = libro.createFont();
        f.setBold(true);
        f.setFontHeightInPoints((short) 14);
        titulo.setFont(f);
        CellStyle negrita = libro.createCellStyle();
        Font f2 = libro.createFont();
        f2.setBold(true);
        negrita.setFont(f2);
        hoja.setColumnWidth(0, 24 * 256);
        hoja.setColumnWidth(1, 95 * 256);

        String[][] lineas = {
                {"CÓMO USAR ESTE ARCHIVO", ""},
                {"1.", "Llena la hoja \"Personal\": una fila por trabajador. No cambies los nombres de las columnas (el orden sí puede variar)."},
                {"2.", "Las columnas con * son obligatorias: DNI, Nombres y Apellidos."},
                {"3.", "Guarda el archivo como Excel (.xlsx) y súbelo en Personal → Importar Excel."},
                {"4.", "Si una sola fila tiene un error, NO se guarda nada: el sistema te dice la fila y el motivo. Corrige y vuelve a subir."},
                {"5.", "Un trabajador que ya existe (mismo DNI) se actualiza. Una celda vacía deja el dato como estaba."},
                {"6.", "Puedes descargar el personal actual con \"Exportar personal\", editarlo aquí y volver a subirlo."},
                {"", ""},
                {"COLUMNA", "QUÉ ESCRIBIR"},
                {"DNI*", "Documento de identidad, 8 a 15 letras o números. Es la llave: se usa para saber si el trabajador ya existe."},
                {"Nombres*, Apellidos*", "Texto libre."},
                {"Teléfono", "Opcional."},
                {"Usuario", "Con el que entra al sistema. Si lo dejas vacío se usa el DNI. Sin espacios."},
                {"Contraseña", "Solo al crear. Mínimo 6 caracteres. Si la dejas vacía, la contraseña inicial es el DNI. Al actualizar, vacío = no cambiarla."},
                {"Rol", "OPERARIO o VOLANTE. Vacío = OPERARIO (o el que ya tenía)."},
                {"Categoría", "Debe existir (mira la hoja \"Listas\"). Si es de Jardinería, el descanso será siempre el domingo."},
                {"Sede y Área", "Deben existir (hoja \"Listas\"). Varias áreas de una misma sede se separan con punto y coma: Limpieza; Jardinería. Si el área está en otra sede escribe Sede: Área."},
                {"Día de descanso", "LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO o DOMINGO."},
                {"Fecha de ingreso", "Formato dd/mm/aaaa, por ejemplo 15/03/2025."},
                {"Tipo de contrato", "PLANILLA o RH."},
                {"Banco, N° de cuenta", "Opcional."},
                {"Régimen pensionario", "ONP, INTEGRA, PRIMA, PROFUTURO o HABITAT."},
                {"", ""},
                {"EJEMPLO", "DNI 45678912 | Nombres Ana María | Apellidos Pérez Ruiz | Rol OPERARIO | Categoría Limpieza | Sede Sede Central | Área Piso 1 | Descanso DOMINGO | Ingreso 15/03/2025 | Contrato PLANILLA | Régimen ONP"}
        };
        int i = 0;
        for (String[] par : lineas) {
            Row r = hoja.createRow(i);
            Cell a = r.createCell(0);
            a.setCellValue(par[0]);
            r.createCell(1).setCellValue(par[1]);
            if (i == 0) {
                a.setCellStyle(titulo);
            } else if (par[1].equals("QUÉ ESCRIBIR") || par[0].equals("EJEMPLO")) {
                a.setCellStyle(negrita);
            }
            i++;
        }
    }

    // ------------------------------------------------------------------ Importación

    @Transactional
    public Resultado importar(InputStream archivo) {
        List<ErrorFila> errores = new ArrayList<>();
        Workbook libro;
        try {
            libro = new XSSFWorkbook(archivo);
        } catch (Exception e) {
            errores.add(new ErrorFila(0, "El archivo no es un Excel .xlsx válido. Usa la plantilla del sistema y guárdalo como \"Libro de Excel (.xlsx)\"."));
            return new Resultado(false, 0, 0, 0, errores);
        }
        try (libro) {
            Sheet hoja = libro.getSheet(HOJA_PERSONAL) != null ? libro.getSheet(HOJA_PERSONAL) : libro.getSheetAt(0);
            Map<Integer, Integer> columnas = leerEncabezados(hoja);
            for (int obligatoria : new int[]{C_DNI, C_NOMBRES, C_APELLIDOS}) {
                if (!columnas.containsKey(obligatoria)) {
                    errores.add(new ErrorFila(1, "Falta la columna \"" + COLUMNAS[obligatoria].replace("*", "")
                            + "\". Descarga la plantilla y no cambies los nombres de las columnas."));
                }
            }
            if (!errores.isEmpty()) {
                return new Resultado(false, 0, 0, 0, errores);
            }
            return procesar(hoja, columnas, errores);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo cerrar el Excel", e);
        }
    }

    private Map<Integer, Integer> leerEncabezados(Sheet hoja) {
        Map<Integer, Integer> columnas = new HashMap<>(); // columna lógica -> índice real en el Excel
        Row enc = hoja.getRow(hoja.getFirstRowNum());
        if (enc == null) {
            return columnas;
        }
        DataFormatter fmt = new DataFormatter();
        for (Cell c : enc) {
            Integer logica = ALIAS.get(clave(fmt.formatCellValue(c)));
            if (logica != null) {
                columnas.putIfAbsent(logica, c.getColumnIndex());
            }
        }
        return columnas;
    }

    private Resultado procesar(Sheet hoja, Map<Integer, Integer> columnas, List<ErrorFila> errores) {
        // Catálogos y personal existente, cargados una sola vez
        List<Usuario> todos = usuarioRepository.findAll();
        Map<String, Usuario> porDni = new HashMap<>();
        Map<String, Usuario> porUsuario = new HashMap<>();
        for (Usuario u : todos) {
            if (u.getDni() != null) porDni.put(u.getDni().toLowerCase(), u);
            if (u.getUsername() != null) porUsuario.put(u.getUsername().toLowerCase(), u);
        }
        Map<String, Categoria> categorias = new HashMap<>();
        categoriaRepository.findAll().forEach(c -> categorias.put(norm(c.getNombre()), c));
        List<Area> areas = areaRepository.findAll();
        Rol rolOperario = rolRepository.findByNombre("ROLE_OPERARIO").orElse(null);
        Rol rolVolante = rolRepository.findByNombre("ROLE_VOLANTE").orElse(null);

        DataFormatter fmt = new DataFormatter();
        Set<String> dnisArchivo = new HashSet<>();
        Set<String> usuariosArchivo = new HashSet<>();
        List<Usuario> aGuardar = new ArrayList<>();
        int creados = 0, actualizados = 0, leidas = 0;

        for (int i = hoja.getFirstRowNum() + 1; i <= hoja.getLastRowNum(); i++) {
            Row row = hoja.getRow(i);
            if (row == null || filaVacia(row, columnas, fmt)) {
                continue;
            }
            leidas++;
            int nFila = i + 1; // como lo ve el usuario en Excel
            if (leidas > MAX_FILAS) {
                errores.add(new ErrorFila(nFila, "El archivo supera el máximo de " + MAX_FILAS + " trabajadores. Divídelo en partes."));
                break;
            }
            List<String> fallos = new ArrayList<>();

            String dni = normalizarDni(valor(row, columnas, C_DNI, fmt));
            if (dni.isEmpty()) {
                fallos.add("DNI vacío");
            } else if (!dni.matches("[A-Za-z0-9]{8,15}")) {
                fallos.add("DNI \"" + dni + "\" no es válido (8 a 15 letras o números, sin espacios ni símbolos)");
            } else if (!dnisArchivo.add(dni.toLowerCase())) {
                fallos.add("DNI " + dni + " repetido en el archivo");
            }

            String nombres = valor(row, columnas, C_NOMBRES, fmt);
            String apellidos = valor(row, columnas, C_APELLIDOS, fmt);
            if (nombres.isEmpty()) fallos.add("Nombres vacío");
            if (apellidos.isEmpty()) fallos.add("Apellidos vacío");
            if (nombres.length() > 100) fallos.add("Nombres supera 100 caracteres");
            if (apellidos.length() > 100) fallos.add("Apellidos supera 100 caracteres");

            Usuario existente = dni.isEmpty() ? null : porDni.get(dni.toLowerCase());
            if (existente != null && esUsuarioDelSistema(existente)) {
                fallos.add("El DNI " + dni + " pertenece a un usuario del sistema (administrador o supervisor): no se modifica por Excel");
                existente = null;
            }
            boolean nuevo = existente == null;

            String telefono = valor(row, columnas, C_TELEFONO, fmt);
            if (telefono.length() > 20) fallos.add("Teléfono supera 20 caracteres");

            String username = valor(row, columnas, C_USUARIO, fmt);
            if (username.isEmpty() && nuevo) username = dni;
            if (!username.isEmpty()) {
                if (username.length() > 50 || username.matches(".*\\s.*")) {
                    fallos.add("Usuario \"" + username + "\" no es válido (máximo 50 caracteres y sin espacios)");
                } else {
                    Usuario dueno = porUsuario.get(username.toLowerCase());
                    boolean ocupado = dueno != null && (nuevo || !dueno.getId().equals(existente.getId()));
                    if (ocupado) fallos.add("El usuario \"" + username + "\" ya está en uso por otra persona");
                    else if (!usuariosArchivo.add(username.toLowerCase())) fallos.add("Usuario \"" + username + "\" repetido en el archivo");
                }
            }

            String password = valor(row, columnas, C_PASSWORD, fmt);
            if (password.isEmpty() && nuevo) password = dni;
            if (!password.isEmpty() && password.length() < 6) {
                fallos.add("La contraseña debe tener al menos 6 caracteres (si la dejas vacía se usa el DNI, que también debe tener 6 o más)");
            }

            // Rol
            Rol rol = null;
            String rolTexto = norm(valor(row, columnas, C_ROL, fmt)).replace("role_", "").replace("role ", "");
            if (!rolTexto.isEmpty()) {
                if (rolTexto.equals("operario")) rol = rolOperario;
                else if (rolTexto.equals("volante")) rol = rolVolante;
                else fallos.add("Rol \"" + valor(row, columnas, C_ROL, fmt) + "\" no válido (usa OPERARIO o VOLANTE)");
                if (rol == null && (rolTexto.equals("operario") || rolTexto.equals("volante"))) {
                    fallos.add("El rol " + rolTexto.toUpperCase() + " no existe en el sistema");
                }
            } else if (nuevo) {
                rol = rolOperario;
                if (rol == null) fallos.add("El rol OPERARIO no existe en el sistema");
            }

            // Categoría
            Categoria categoria = null;
            String catTexto = valor(row, columnas, C_CATEGORIA, fmt);
            if (!catTexto.isEmpty()) {
                categoria = categorias.get(norm(catTexto));
                if (categoria == null) fallos.add("Categoría \"" + catTexto + "\" no existe. Revisa la hoja \"Listas\"");
            }

            // Sede y áreas
            Set<Area> areasFila = null;
            String sedeTexto = valor(row, columnas, C_SEDE, fmt);
            String areaTexto = valor(row, columnas, C_AREA, fmt);
            if (!areaTexto.isEmpty()) {
                areasFila = new HashSet<>();
                for (String ficha : areaTexto.split("[;\n]")) {
                    if (ficha.isBlank()) continue;
                    String sedeFicha = sedeTexto;
                    String areaFicha = ficha.trim();
                    int dosPuntos = areaFicha.indexOf(':');
                    if (dosPuntos > 0) {
                        sedeFicha = areaFicha.substring(0, dosPuntos).trim();
                        areaFicha = areaFicha.substring(dosPuntos + 1).trim();
                    }
                    String sedeNorm = norm(sedeFicha);
                    String areaNorm = norm(areaFicha);
                    List<Area> coincide = areas.stream()
                            .filter(a -> norm(a.getNombre()).equals(areaNorm))
                            .filter(a -> sedeNorm.isEmpty() || norm(a.getSede().getNombre()).equals(sedeNorm))
                            .toList();
                    if (coincide.isEmpty()) {
                        fallos.add("Área \"" + areaFicha + "\"" + (sedeFicha.isEmpty() ? "" : " en la sede \"" + sedeFicha + "\"")
                                + " no existe. Revisa la hoja \"Listas\"");
                    } else if (coincide.size() > 1) {
                        fallos.add("El área \"" + areaFicha + "\" existe en varias sedes: indica la Sede");
                    } else {
                        areasFila.add(coincide.get(0));
                    }
                }
            } else if (!sedeTexto.isEmpty()) {
                fallos.add("Indicaste la sede \"" + sedeTexto + "\" pero no el Área");
            }

            // Día de descanso
            String descanso = norm(valor(row, columnas, C_DESCANSO, fmt)).toUpperCase();
            if (!descanso.isEmpty() && !DIAS.contains(descanso)) {
                fallos.add("Día de descanso \"" + valor(row, columnas, C_DESCANSO, fmt) + "\" no válido (LUNES a DOMINGO)");
                descanso = "";
            }

            // Fecha de ingreso
            LocalDate ingreso = null;
            boolean traeFecha = false;
            Integer colFecha = columnas.get(C_INGRESO);
            if (colFecha != null) {
                Cell c = row.getCell(colFecha);
                if (c != null && c.getCellType() != CellType.BLANK) {
                    String crudo = fmt.formatCellValue(c).trim();
                    if (!crudo.isEmpty()) {
                        traeFecha = true;
                        ingreso = leerFecha(c, crudo);
                        if (ingreso == null) {
                            fallos.add("Fecha de ingreso \"" + crudo + "\" no válida (usa dd/mm/aaaa, ej. 15/03/2025)");
                        }
                    }
                }
            }

            String contrato = norm(valor(row, columnas, C_CONTRATO, fmt)).toUpperCase();
            if (!contrato.isEmpty() && !CONTRATOS.contains(contrato)) {
                fallos.add("Tipo de contrato \"" + valor(row, columnas, C_CONTRATO, fmt) + "\" no válido (PLANILLA o RH)");
            }
            String banco = valor(row, columnas, C_BANCO, fmt);
            if (banco.length() > 60) fallos.add("Banco supera 60 caracteres");
            String cuenta = valor(row, columnas, C_CUENTA, fmt);
            if (cuenta.length() > 40) fallos.add("N° de cuenta supera 40 caracteres");
            String regimen = norm(valor(row, columnas, C_REGIMEN, fmt)).toUpperCase();
            if (!regimen.isEmpty() && !REGIMENES.contains(regimen)) {
                fallos.add("Régimen pensionario \"" + valor(row, columnas, C_REGIMEN, fmt) + "\" no válido (ONP, INTEGRA, PRIMA, PROFUTURO o HABITAT)");
            }

            if (!fallos.isEmpty()) {
                errores.add(new ErrorFila(nFila, String.join("; ", fallos)));
                continue;
            }

            // Sin errores en esta fila: se arma el usuario (todavía no se guarda)
            Usuario u = nuevo ? new Usuario() : existente;
            if (nuevo) {
                u.setActivo(true);
                u.setIntentosFallidos(0);
            } else if (Boolean.TRUE.equals(u.getEliminado())) {
                u.setEliminado(false); // un trabajador eliminado que vuelve en el Excel se reactiva
                u.setActivo(true);
            }
            u.setDni(dni);
            u.setNombres(nombres);
            u.setApellidos(apellidos);
            if (!telefono.isEmpty() || nuevo) u.setTelefono(telefono.isEmpty() ? null : telefono);
            if (!username.isEmpty()) u.setUsername(username);
            if (!password.isEmpty()) {
                u.setPassword(encoder.encode(password));
                u.setDebeCambiarPassword(true);
                u.setIntentosFallidos(0);
                u.setBloqueadoHasta(null);
            }
            if (rol != null) u.setRoles(new HashSet<>(Set.of(rol)));
            if (categoria != null) u.setCategoria(categoria);
            if (areasFila != null) u.setAreas(areasFila);
            if (!descanso.isEmpty()) u.setDiaDescanso(descanso);
            if (traeFecha) u.setFechaIngreso(ingreso);
            if (!contrato.isEmpty()) u.setTipoContrato(contrato);
            if (!banco.isEmpty()) u.setBanco(banco);
            if (!cuenta.isEmpty()) u.setNumeroCuenta(cuenta);
            if (!regimen.isEmpty()) u.setRegimenPensionario(regimen);
            // RN-03: el personal de Jardinería descansa siempre los domingos
            if (ReglaJardineria.esJardinero(u)) u.setDiaDescanso(ReglaJardineria.DIA_DESCANSO);

            aGuardar.add(u);
            if (nuevo) creados++; else actualizados++;
        }

        if (leidas == 0 && errores.isEmpty()) {
            errores.add(new ErrorFila(0, "El archivo no tiene trabajadores: llena la hoja \"Personal\" desde la fila 2."));
        }
        if (!errores.isEmpty()) {
            return new Resultado(false, leidas, 0, 0, errores);
        }
        usuarioRepository.saveAll(aGuardar);
        return new Resultado(true, leidas, creados, actualizados, List.of());
    }

    // ------------------------------------------------------------------ Utilidades

    private static boolean esUsuarioDelSistema(Usuario u) {
        return u.getRoles() != null && u.getRoles().stream()
                .anyMatch(r -> "ROLE_ADMIN".equals(r.getNombre()) || "ROLE_SUPERVISOR".equals(r.getNombre()));
    }

    private static boolean filaVacia(Row row, Map<Integer, Integer> columnas, DataFormatter fmt) {
        for (int idx : columnas.values()) {
            Cell c = row.getCell(idx);
            if (c != null && !fmt.formatCellValue(c).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String valor(Row row, Map<Integer, Integer> columnas, int logica, DataFormatter fmt) {
        Integer idx = columnas.get(logica);
        if (idx == null) {
            return "";
        }
        Cell c = row.getCell(idx);
        return c == null ? "" : fmt.formatCellValue(c).trim();
    }

    // Excel quita los ceros iniciales a los DNI numéricos: se devuelven a 8 dígitos
    static String normalizarDni(String crudo) {
        String dni = crudo.replaceAll("\\s+", "");
        if (dni.matches("\\d{1,7}")) {
            return String.format("%08d", Long.parseLong(dni));
        }
        return dni;
    }

    private static LocalDate leerFecha(Cell c, String crudo) {
        if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        for (String patron : new String[]{"d/M/yyyy", "d-M-yyyy", "yyyy-M-d", "d/M/yy"}) {
            try {
                return LocalDate.parse(crudo, DateTimeFormatter.ofPattern(patron));
            } catch (DateTimeParseException ignorado) {
                // prueba el siguiente formato
            }
        }
        return null;
    }

    // Texto sin tildes, en minúsculas y con espacios simples: para comparar lo que escribe una persona
    static String norm(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase().trim().replaceAll("\\s+", " ");
    }

    // Nombre de columna comparable: "N° de cuenta" -> "ndecuenta"
    static String clave(String encabezado) {
        return norm(encabezado).replaceAll("[^a-z0-9]", "");
    }
}
