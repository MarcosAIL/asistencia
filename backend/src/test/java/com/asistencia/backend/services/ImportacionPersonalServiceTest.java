package com.asistencia.backend.services;

import com.asistencia.backend.models.*;
import com.asistencia.backend.repository.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ImportacionPersonalServiceTest {

    private UsuarioRepository usuarios;
    private AreaRepository areas;
    private CategoriaRepository categorias;
    private RolRepository roles;
    private ImportacionPersonalService servicio;
    private final List<Usuario> bd = new ArrayList<>();

    private static final String[] ENC = {"DNI*", "Nombres*", "Apellidos*", "Teléfono", "Usuario", "Contraseña", "Rol",
            "Categoría", "Sede", "Área", "Día de descanso", "Fecha de ingreso", "Tipo de contrato", "Banco",
            "N° de cuenta", "Régimen pensionario"};

    @BeforeEach
    void setUp() {
        usuarios = mock(UsuarioRepository.class);
        areas = mock(AreaRepository.class);
        categorias = mock(CategoriaRepository.class);
        roles = mock(RolRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(any())).thenAnswer(i -> "hash:" + i.getArgument(0));

        Sede sede = new Sede();
        sede.setId(1L);
        sede.setNombre("Sede Central");
        Area limpieza = new Area();
        limpieza.setId(10L);
        limpieza.setNombre("Limpieza");
        limpieza.setSede(sede);
        Area jardin = new Area();
        jardin.setId(11L);
        jardin.setNombre("Jardines");
        jardin.setSede(sede);
        when(areas.findAll()).thenReturn(List.of(limpieza, jardin));

        Categoria cLimpieza = new Categoria();
        cLimpieza.setId(1L);
        cLimpieza.setNombre("Limpieza");
        Categoria cJardin = new Categoria();
        cJardin.setId(2L);
        cJardin.setNombre("Jardinería y Áreas Verdes");
        when(categorias.findAll()).thenReturn(List.of(cLimpieza, cJardin));

        when(roles.findByNombre("ROLE_OPERARIO")).thenReturn(Optional.of(new Rol("ROLE_OPERARIO")));
        when(roles.findByNombre("ROLE_VOLANTE")).thenReturn(Optional.of(new Rol("ROLE_VOLANTE")));

        Usuario admin = new Usuario("admin", "x", "Administrador", "Principal", "00000000", null);
        admin.setId(1L);
        admin.setRoles(new HashSet<>(Set.of(new Rol("ROLE_ADMIN"))));
        bd.add(admin);
        when(usuarios.findAll()).thenAnswer(i -> new ArrayList<>(bd));

        servicio = new ImportacionPersonalService(usuarios, areas, categorias, roles, encoder);
    }

    private byte[] excel(String[]... filas) throws Exception {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Personal");
            Row enc = hoja.createRow(0);
            for (int i = 0; i < ENC.length; i++) enc.createCell(i).setCellValue(ENC[i]);
            int r = 1;
            for (String[] fila : filas) {
                Row row = hoja.createRow(r++);
                for (int i = 0; i < fila.length; i++) {
                    if (fila[i] != null) row.createCell(i).setCellValue(fila[i]);
                }
            }
            libro.write(out);
            return out.toByteArray();
        }
    }

    private ImportacionPersonalService.Resultado importar(byte[] datos) {
        return servicio.importar(new ByteArrayInputStream(datos));
    }

    @SuppressWarnings("unchecked")
    private List<Usuario> guardados() {
        ArgumentCaptor<List<Usuario>> cap = ArgumentCaptor.forClass(List.class);
        verify(usuarios).saveAll(cap.capture());
        return cap.getValue();
    }

    @Test
    void creaTrabajadorConValoresPorDefecto() throws Exception {
        var res = importar(excel(new String[]{"45678912", "Ana María", "Pérez Ruiz"}));
        assertTrue(res.importado(), res.errores().toString());
        assertEquals(1, res.creados());
        Usuario u = guardados().get(0);
        assertEquals("45678912", u.getUsername());              // usuario por defecto = DNI
        assertEquals("hash:45678912", u.getPassword());          // contraseña inicial = DNI
        assertEquals("ROLE_OPERARIO", u.getRoles().iterator().next().getNombre());
    }

    @Test
    void completaCeroInicialDelDni() throws Exception {
        var res = importar(excel(new String[]{"4567891", "Luis", "Soto"}));
        assertTrue(res.importado());
        assertEquals("04567891", guardados().get(0).getDni());
    }

    @Test
    void leeAreaCategoriaYFechaSinImportarTildesNiMayusculas() throws Exception {
        var res = importar(excel(new String[]{"11111111", "Rosa", "Díaz", null, null, null, "volante", "limpieza",
                "sede central", "LIMPIEZA; jardines", "domingo", "15/03/2025", "planilla", "BCP", "1234", "onp"}));
        assertTrue(res.importado(), res.errores().toString());
        Usuario u = guardados().get(0);
        assertEquals(2, u.getAreas().size());
        assertEquals("Limpieza", u.getCategoria().getNombre());
        assertEquals("2025-03-15", u.getFechaIngreso().toString());
        assertEquals("PLANILLA", u.getTipoContrato());
        assertEquals("ONP", u.getRegimenPensionario());
        assertEquals("ROLE_VOLANTE", u.getRoles().iterator().next().getNombre());
    }

    @Test
    void jardineriaDescansaSiempreElDomingo() throws Exception {
        var res = importar(excel(new String[]{"22222222", "Pedro", "Rojas", null, null, null, null,
                "Jardinería y Áreas Verdes", null, null, "LUNES"}));
        assertTrue(res.importado(), res.errores().toString());
        assertEquals("DOMINGO", guardados().get(0).getDiaDescanso());
    }

    @Test
    void siHayUnErrorNoSeGuardaNadaYSeIndicaLaFila() throws Exception {
        var res = importar(excel(
                new String[]{"33333333", "Bien", "Hecho"},
                new String[]{"44444444", "Mal", "Hecho", null, null, null, null, "Inexistente"},
                new String[]{"", "Sin", "Dni"}));
        assertFalse(res.importado());
        assertEquals(2, res.errores().size());
        assertEquals(3, res.errores().get(0).fila());   // fila 3 de Excel (2.ª de datos)
        assertTrue(res.errores().get(0).mensaje().contains("Categoría"));
        assertEquals(4, res.errores().get(1).fila());
        verify(usuarios, never()).saveAll(any());
    }

    @Test
    void rechazaDniRepetidoEnElArchivoYUsuarioEnUso() throws Exception {
        Usuario existente = new Usuario("jperez", "x", "Juan", "Pérez", "99999999", null);
        existente.setId(5L);
        existente.setRoles(new HashSet<>(Set.of(new Rol("ROLE_OPERARIO"))));
        bd.add(existente);
        var res = importar(excel(
                new String[]{"55555555", "A", "A"},
                new String[]{"55555555", "B", "B"},
                new String[]{"66666666", "C", "C", null, "jperez"}));
        assertFalse(res.importado());
        assertTrue(res.errores().stream().anyMatch(e -> e.mensaje().contains("repetido")));
        assertTrue(res.errores().stream().anyMatch(e -> e.mensaje().contains("ya está en uso")));
    }

    @Test
    void actualizaTrabajadorExistenteYConservaLoQueVieneVacio() throws Exception {
        Usuario existente = new Usuario("jperez", "hash-viejo", "Juan", "Pérez", "99999999", "999");
        existente.setId(5L);
        existente.setBanco("BBVA");
        existente.setRoles(new HashSet<>(Set.of(new Rol("ROLE_OPERARIO"))));
        bd.add(existente);
        var res = importar(excel(new String[]{"99999999", "Juan Carlos", "Pérez"}));
        assertTrue(res.importado(), res.errores().toString());
        assertEquals(1, res.actualizados());
        assertEquals(0, res.creados());
        Usuario u = guardados().get(0);
        assertEquals("Juan Carlos", u.getNombres());
        assertEquals("BBVA", u.getBanco());               // vacío = se conserva
        assertEquals("hash-viejo", u.getPassword());      // contraseña vacía = no se cambia
        assertEquals("jperez", u.getUsername());
    }

    @Test
    void noModificaAlAdministradorPorExcel() throws Exception {
        var res = importar(excel(new String[]{"00000000", "Hacker", "X"}));
        assertFalse(res.importado());
        assertTrue(res.errores().get(0).mensaje().contains("usuario del sistema"));
    }

    @Test
    void archivoQueNoEsExcelDaUnMensajeClaro() {
        var res = importar("esto no es excel".getBytes());
        assertFalse(res.importado());
        assertTrue(res.errores().get(0).mensaje().contains(".xlsx"));
    }

    @Test
    void plantillaSeAbreYTieneLasColumnas() throws Exception {
        when(categorias.count()).thenReturn(2L);
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(servicio.plantilla()))) {
            Sheet hoja = libro.getSheet("Personal");
            assertEquals("DNI*", hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Régimen pensionario", hoja.getRow(0).getCell(15).getStringCellValue());
            assertNotNull(libro.getSheet("Instrucciones"));
            assertNotNull(libro.getSheet("Listas"));
        }
    }

    @Test
    void loExportadoSePuedeVolverASubir() throws Exception {
        Usuario u = new Usuario("rdiaz", "x", "Rosa", "Díaz", "11111111", "987");
        u.setId(7L);
        u.setRoles(new HashSet<>(Set.of(new Rol("ROLE_OPERARIO"))));
        u.setBanco("BCP");
        u.setFechaIngreso(java.time.LocalDate.of(2025, 3, 15));
        bd.add(u);
        when(usuarios.findByEliminadoFalse()).thenReturn(new ArrayList<>(bd));
        when(categorias.count()).thenReturn(2L);

        byte[] xlsx = servicio.exportar();
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertEquals(2, libro.getSheet("Personal").getPhysicalNumberOfRows()); // encabezado + Rosa (sin admin)
        }
        var res = importar(xlsx);
        assertTrue(res.importado(), res.errores().toString());
        assertEquals(1, res.actualizados());
        Usuario guardado = guardados().get(0);
        assertEquals("2025-03-15", guardado.getFechaIngreso().toString());
        assertEquals("BCP", guardado.getBanco());
    }
}
