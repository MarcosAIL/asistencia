package com.asistencia.backend.services;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.payload.request.AsistenciaManualCreateRequest;
import com.asistencia.backend.payload.request.AusenciaRangoRequest;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.AuditoriaAsistenciaRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AsistenciaManualServiceTest {

    private static final LocalDate DIA = LocalDate.of(2026, 11, 3);

    @TempDir Path carpeta;

    private AsistenciaRepository asistencias;
    private AsignacionTurnoRepository asignaciones;
    private AuditoriaAsistenciaRepository auditoria;
    private AsistenciaManualService servicio;
    private Usuario trabajador;
    private final List<Asistencia> guardadas = new ArrayList<>();

    @BeforeEach
    void setUp() {
        asistencias = mock(AsistenciaRepository.class);
        asignaciones = mock(AsignacionTurnoRepository.class);
        auditoria = mock(AuditoriaAsistenciaRepository.class);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        trabajador = new Usuario("op1", "x", "Ana", "Pérez", "1", null);
        trabajador.setId(1L);
        Usuario supervisor = new Usuario("sup", "x", "Sara", "Díaz", "2", null);
        when(usuarios.findById(1L)).thenReturn(Optional.of(trabajador));
        when(usuarios.findByUsername("sup")).thenReturn(Optional.of(supervisor));
        when(asistencias.findByUsuarioAndFechaOrderByIdAsc(any(), any())).thenReturn(List.of());
        when(asistencias.save(any())).thenAnswer(i -> {
            guardadas.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(asignaciones.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(any(), any())).thenReturn(List.of());
        servicio = new AsistenciaManualService(asistencias, asignaciones, auditoria, usuarios,
                Clock.systemDefaultZone(), carpeta.toString());
    }

    private AusenciaRangoRequest vacaciones(LocalDate desde, LocalDate hasta) {
        AusenciaRangoRequest r = new AusenciaRangoRequest();
        r.setUsuarioId(1L);
        r.setDesde(desde);
        r.setHasta(hasta);
        r.setTipoAusencia("v");
        r.setMotivo("Vacaciones aprobadas");
        return r;
    }

    @Test
    void vacacionesCreanUnRegistroPorDiaYRespetanLosDiasTrabajados() {
        Asistencia trabajado = new Asistencia();
        trabajado.setHoraEntrada(LocalTime.of(7, 0));
        when(asistencias.findByUsuarioAndFechaOrderByIdAsc(trabajador, DIA.plusDays(1))).thenReturn(List.of(trabajado));

        String msg = servicio.registrarAusencia(vacaciones(DIA, DIA.plusDays(2)), "sup");

        assertTrue(msg.startsWith("Ausencia registrada en 2 día(s)."), msg);
        assertTrue(msg.contains(DIA.plusDays(1).toString()));
        assertEquals(2, guardadas.size());
        assertTrue(guardadas.stream().allMatch(a -> "JUSTIFICADO".equals(a.getEstado()) && "V".equals(a.getTipoAusencia())));
        assertTrue(guardadas.stream().allMatch(a -> a.getAsignacion() == null), "registro de día completo");
        verify(auditoria, times(2)).save(any());
    }

    @Test
    void vacacionesConviertenLasFaltasAutomaticasDeCadaTurno() {
        Asistencia falta1 = new Asistencia();
        falta1.setEstado("FALTA");
        Asistencia falta2 = new Asistencia();
        falta2.setEstado("FALTA");
        when(asistencias.findByUsuarioAndFechaOrderByIdAsc(trabajador, DIA)).thenReturn(List.of(falta1, falta2));

        servicio.registrarAusencia(vacaciones(DIA, DIA), "sup");

        assertEquals("JUSTIFICADO", falta1.getEstado());
        assertEquals("JUSTIFICADO", falta2.getEstado());
        assertEquals("V", falta2.getTipoAusencia());
    }

    @Test
    void tipoDeAusenciaInvalidoSeRechaza() {
        AusenciaRangoRequest r = vacaciones(DIA, DIA);
        r.setTipoAusencia("XX");

        assertThrows(ReglaNegocioException.class, () -> servicio.registrarAusencia(r, "sup"));
    }

    @Test
    void conVariosTurnosElRegistroManualPideElegirTurno() {
        Turno t = new Turno();
        t.setNombre("Mañana");
        AsignacionTurno a1 = new AsignacionTurno();
        a1.setId(1L);
        a1.setTurno(t);
        AsignacionTurno a2 = new AsignacionTurno();
        a2.setId(2L);
        a2.setTurno(t);
        when(asignaciones.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(trabajador, DIA)).thenReturn(List.of(a1, a2));
        AsistenciaManualCreateRequest req = new AsistenciaManualCreateRequest();
        req.setUsuarioId(1L);
        req.setFecha(DIA);
        req.setEstado("PUNTUAL");
        req.setMotivoJustificacion("Falla del lector");

        ReglaNegocioException e = assertThrows(ReglaNegocioException.class, () -> servicio.crear(req, "sup"));
        assertTrue(e.getMessage().contains("2 turnos"));

        req.setAsignacionId(2L);
        when(asistencias.findFirstByAsignacionOrderByIdAsc(a2)).thenReturn(Optional.empty());
        Asistencia creada = servicio.crear(req, "sup");
        assertSame(a2, creada.getAsignacion());
    }

    @Test
    void sustentoPdfSeGuardaYUnArchivoFalsoSeRechaza() throws Exception {
        Asistencia a = new Asistencia();
        a.setId(7L);
        when(asistencias.findById(7L)).thenReturn(Optional.of(a));

        MockMultipartFile falso = new MockMultipartFile("archivo", "cita.pdf", "application/pdf", "hola".getBytes());
        assertThrows(ReglaNegocioException.class, () -> servicio.adjuntarSustento(7L, falso, "sup"));

        byte[] pdf = "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        servicio.adjuntarSustento(7L, new MockMultipartFile("archivo", "../../cita médica.pdf", "application/pdf", pdf), "sup");

        assertEquals("cita médica.pdf", a.getSustentoNombre(), "sin rutas en el nombre");
        Path guardado = servicio.rutaSustento(a).orElseThrow();
        assertTrue(guardado.startsWith(carpeta));
        assertArrayEquals(pdf, Files.readAllBytes(guardado));
    }

    @Test
    void sustentoDeMasDeCincoMegasSeRechaza() {
        Asistencia a = new Asistencia();
        when(asistencias.findById(7L)).thenReturn(Optional.of(a));
        byte[] grande = new byte[(int) AsistenciaManualService.MAX_SUSTENTO_BYTES + 1];
        System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, grande, 0, 5);

        assertThrows(ReglaNegocioException.class, () ->
                servicio.adjuntarSustento(7L, new MockMultipartFile("archivo", "g.pdf", "application/pdf", grande), "sup"));
    }

    @Test
    void rutaManipuladaNoSaleDeLaCarpeta() {
        Asistencia a = new Asistencia();
        a.setSustentoArchivo("../../application.properties");
        assertTrue(servicio.rutaSustento(a).isEmpty());
    }
}
