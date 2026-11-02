package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.MarcacionRequest;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.IncidenciaRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Validaciones de la marcación (RF11 QR dinámico, RF12 rango horario, RF13 geocerca, RF14 incidencias
 * y validación del área asignada) sin base de datos: los repositorios se simulan con Mockito.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MarcacionControllerTest {

    // Coordenadas de referencia (Tarapoto) y un punto a ~1 km
    private static final double LAT_SEDE = -6.4876;
    private static final double LON_SEDE = -76.3653;
    private static final double LAT_LEJOS = -6.4966;

    @Mock UsuarioRepository usuarioRepository;
    @Mock AsignacionTurnoRepository asignacionRepository;
    @Mock AsistenciaRepository asistenciaRepository;
    @Mock IncidenciaRepository incidenciaRepository;

    @InjectMocks MarcacionController controller;

    private final Authentication auth = new UsernamePasswordAuthenticationToken("op1", null);
    private Usuario operario;
    private Sede sedeA;
    private Sede sedeB;
    private Area areaLimpiezaA;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "qrSecret", "secreto-de-prueba");
        ReflectionTestUtils.setField(controller, "permitirTokensPrueba", false);

        sedeA = sede(1L, "Hospital A");
        sedeB = sede(2L, "Hospital B");
        areaLimpiezaA = new Area();
        areaLimpiezaA.setId(10L);
        areaLimpiezaA.setNombre("Limpieza");
        areaLimpiezaA.setSede(sedeA);

        operario = new Usuario("op1", "x", "Juan", "Pérez", "12345678", null);
        operario.setId(100L);
        operario.getAreas().add(areaLimpiezaA);

        when(usuarioRepository.findByUsername("op1")).thenReturn(Optional.of(operario));
        when(asistenciaRepository.findByUsuarioAndFecha(any(), any())).thenReturn(Optional.empty());
        when(asistenciaRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Sede sede(Long id, String nombre) {
        Sede s = new Sede();
        s.setId(id);
        s.setNombre(nombre);
        s.setLatitud(LAT_SEDE);
        s.setLongitud(LON_SEDE);
        s.setRadioPermitido(100.0);
        return s;
    }

    // Turno de hoy que empezó hace `minutosDesdeInicio` minutos y dura 4 horas
    private void asignarTurnoIniciadoHace(long minutosDesdeInicio) {
        Turno turno = new Turno();
        turno.setNombre("Turno de prueba");
        LocalTime inicio = LocalTime.now().minusMinutes(minutosDesdeInicio).withSecond(0).withNano(0);
        turno.setHoraInicio(inicio);
        turno.setHoraFin(inicio.plusHours(4));
        AsignacionTurno asig = new AsignacionTurno();
        asig.setUsuario(operario);
        asig.setTurno(turno);
        asig.setFecha(LocalDate.now());
        when(asignacionRepository.findByUsuarioAndFecha(operario, LocalDate.now())).thenReturn(Optional.of(asig));
    }

    @SuppressWarnings("unchecked")
    private String qrDeSede(long sedeId) {
        ResponseEntity<?> res = controller.obtenerQrDinamico(sedeId);
        return (String) ((Map<String, Object>) res.getBody()).get("token");
    }

    private ResponseEntity<?> marcarEntrada(String token, double lat) {
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo("ENTRADA");
        req.setQrToken(token);
        req.setLatitud(lat);
        req.setLongitud(LON_SEDE);
        return controller.registrarMarcacion(req, auth);
    }

    private String tipoIncidenciaRegistrada() {
        ArgumentCaptor<Incidencia> captor = ArgumentCaptor.forClass(Incidencia.class);
        verify(incidenciaRepository).save(captor.capture());
        return captor.getValue().getTipo();
    }

    @Test
    void entradaPuntualConQrDeSuSedeGuardaSedeYArea() {
        asignarTurnoIniciadoHace(-10); // empieza en 10 minutos: dentro de la ventana de 30 min previos

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(200, res.getStatusCode().value());
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository).saveAndFlush(captor.capture());
        assertEquals("PUNTUAL", captor.getValue().getEstado());
        assertEquals(sedeA, captor.getValue().getSede());
        assertEquals(areaLimpiezaA, captor.getValue().getArea());
        verify(incidenciaRepository, never()).save(any());
    }

    @Test
    void entradaDespuesDelInicioEsTardanza() {
        asignarTurnoIniciadoHace(20);

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(200, res.getStatusCode().value());
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository).saveAndFlush(captor.capture());
        assertEquals("TARDANZA", captor.getValue().getEstado());
    }

    @Test
    void qrDeOtraSedeSeRechazaPorAreaNoAsignada() {
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = marcarEntrada(qrDeSede(2L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("AREA_NO_ASIGNADA", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void qrGenericoSinSedeSeRechaza() {
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = marcarEntrada(qrDeSede(0L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("AREA_NO_ASIGNADA", tipoIncidenciaRegistrada());
    }

    @Test
    void trabajadorSinAreaNoPuedeMarcar() {
        operario.getAreas().clear();
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("SIN_AREA", tipoIncidenciaRegistrada());
    }

    @Test
    void areaDeReemplazoDelDiaTienePrioridad() {
        Area areaB = new Area();
        areaB.setId(20L);
        areaB.setNombre("Jardines");
        areaB.setSede(sedeB);
        asignarTurnoIniciadoHace(5);
        asignacionRepository.findByUsuarioAndFecha(operario, LocalDate.now()).get().setAreaOverride(areaB);

        assertEquals(400, marcarEntrada(qrDeSede(1L), LAT_SEDE).getStatusCode().value());
        assertEquals(200, marcarEntrada(qrDeSede(2L), LAT_SEDE).getStatusCode().value());
    }

    @Test
    void qrAdulteradoSeRechaza() {
        asignarTurnoIniciadoHace(5);
        String raw = new String(Base64.getUrlDecoder().decode(qrDeSede(1L)), StandardCharsets.UTF_8);
        String[] partes = raw.split(":");
        String adulterado = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("2:" + partes[1] + ":" + partes[2]).getBytes(StandardCharsets.UTF_8));

        ResponseEntity<?> res = marcarEntrada(adulterado, LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void qrExpiradoSeRechaza() {
        asignarTurnoIniciadoHace(5);
        long hace2Min = System.currentTimeMillis() - 120_000;
        String firma = (String) ReflectionTestUtils.invokeMethod(controller, "generarHmac", "1:" + hace2Min);
        String expirado = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("1:" + hace2Min + ":" + firma).getBytes(StandardCharsets.UTF_8));

        ResponseEntity<?> res = marcarEntrada(expirado, LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void tokensDePruebaDesactivadosEnProduccion() {
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = marcarEntrada("VALID_QR_CODE", LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void marcacionFueraDeLaGeocercaSeRechaza() {
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_LEJOS);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("FUERA_DE_RANGO", tipoIncidenciaRegistrada());
    }

    @Test
    void entradaDemasiadoAnticipadaSeRechaza() {
        asignarTurnoIniciadoHace(-90); // empieza en 1 h 30 min

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("MARCACION_ANTICIPADA", tipoIncidenciaRegistrada());
    }

    @Test
    void sedeSinCoordenadasNoPermiteMarcar() {
        sedeA.setLatitud(null);
        sedeA.setLongitud(null);
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("SEDE_SIN_GEOCERCA", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void mismoQrNoSePuedeUsarDosVeces() {
        asignarTurnoIniciadoHace(5);
        String token = qrDeSede(1L);
        assertEquals(200, marcarEntrada(token, LAT_SEDE).getStatusCode().value());

        MarcacionRequest salida = new MarcacionRequest();
        salida.setTipo("SALIDA");
        salida.setQrToken(token);
        salida.setLatitud(LAT_SEDE);
        salida.setLongitud(LON_SEDE);
        ResponseEntity<?> res = controller.registrarMarcacion(salida, auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_REUTILIZADO", tipoIncidenciaRegistrada());
    }

    @Test
    void intentoRechazadoNoConsumeElQr() {
        asignarTurnoIniciadoHace(5);
        String token = qrDeSede(1L);

        assertEquals(400, marcarEntrada(token, LAT_LEJOS).getStatusCode().value());
        assertEquals(200, marcarEntrada(token, LAT_SEDE).getStatusCode().value());
    }

    @Test
    void salidaAntesDelFinDelTurnoSeRegistraConIncidencia() {
        asignarTurnoIniciadoHace(60); // turno de 4 h: aún faltan 3 h
        Asistencia conEntrada = new Asistencia();
        conEntrada.setUsuario(operario);
        conEntrada.setFecha(LocalDate.now());
        conEntrada.setHoraEntrada(LocalTime.now().minusMinutes(60));
        when(asistenciaRepository.findByUsuarioAndFecha(operario, LocalDate.now())).thenReturn(Optional.of(conEntrada));

        MarcacionRequest salida = new MarcacionRequest();
        salida.setTipo("SALIDA");
        salida.setQrToken(qrDeSede(1L));
        salida.setLatitud(LAT_SEDE);
        salida.setLongitud(LON_SEDE);
        ResponseEntity<?> res = controller.registrarMarcacion(salida, auth);

        assertEquals(200, res.getStatusCode().value());
        assertNotNull(conEntrada.getHoraSalida());
        assertEquals("SALIDA_ANTICIPADA", tipoIncidenciaRegistrada());
    }

    @Test
    void sinTurnoAsignadoSeRechaza() {
        when(asignacionRepository.findByUsuarioAndFecha(any(), any())).thenReturn(Optional.empty());

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("SIN_TURNO", tipoIncidenciaRegistrada());
    }
}
