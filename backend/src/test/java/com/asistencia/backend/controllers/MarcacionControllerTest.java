package com.asistencia.backend.controllers;

import com.asistencia.backend.models.*;
import com.asistencia.backend.payload.request.MarcacionRequest;
import com.asistencia.backend.repository.AsignacionTurnoRepository;
import com.asistencia.backend.repository.AsistenciaRepository;
import com.asistencia.backend.repository.IncidenciaRepository;
import com.asistencia.backend.repository.SedeRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import com.fasterxml.jackson.annotation.JsonIgnore;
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

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Validaciones de la marcación sin base de datos (los repositorios se simulan con Mockito):
 * con internet, botón + geocerca GPS (RF13); sin internet, QR impreso de la sede. También RF12 (rango
 * horario), RF14 (incidencias) y la validación del área asignada.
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
    @Mock SedeRepository sedeRepository;

    @InjectMocks MarcacionController controller;

    private final Authentication auth = new UsernamePasswordAuthenticationToken("op1", null);
    private Usuario operario;
    private Sede sedeA;
    private Sede sedeB;
    private Area areaLimpiezaA;
    private AsignacionTurno asig;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "maxDiasSinConexion", 3);

        sedeA = sede(1L, "Hospital A", LAT_SEDE);
        sedeB = sede(2L, "Hospital B", LAT_LEJOS);
        areaLimpiezaA = area(10L, "Limpieza", sedeA);

        operario = new Usuario("op1", "x", "Juan", "Pérez", "12345678", null);
        operario.setId(100L);
        operario.getAreas().add(areaLimpiezaA);

        when(usuarioRepository.findByUsername("op1")).thenReturn(Optional.of(operario));
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(any(), any())).thenReturn(List.of());
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(any())).thenReturn(Optional.empty());
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(any(), any())).thenReturn(List.of());
        when(asistenciaRepository.findByFecha(any())).thenReturn(List.of());
        when(asistenciaRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sedeRepository.findById(1L)).thenReturn(Optional.of(sedeA));
        when(sedeRepository.findById(2L)).thenReturn(Optional.of(sedeB));
        when(sedeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Sede sede(Long id, String nombre, double lat) {
        Sede s = new Sede();
        s.setId(id);
        s.setNombre(nombre);
        s.setLatitud(lat);
        s.setLongitud(LON_SEDE);
        s.setRadioPermitido(100.0);
        return s;
    }

    private Area area(Long id, String nombre, Sede sede) {
        Area a = new Area();
        a.setId(id);
        a.setNombre(nombre);
        a.setSede(sede);
        return a;
    }

    // Turno de hoy que empezó hace `minutosDesdeInicio` minutos y dura 4 horas
    private void asignarTurnoIniciadoHace(long minutosDesdeInicio) {
        asig = turnoDeHoy(1L, minutosDesdeInicio, 4);
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(operario, LocalDate.now())).thenReturn(List.of(asig));
    }

    private AsignacionTurno turnoDeHoy(long id, long minutosDesdeInicio, int horas) {
        Turno turno = new Turno();
        turno.setId(id);
        turno.setNombre("Turno " + id);
        LocalTime inicio = LocalTime.now().minusMinutes(minutosDesdeInicio).withSecond(0).withNano(0);
        turno.setHoraInicio(inicio);
        turno.setHoraFin(inicio.plusHours(horas));
        AsignacionTurno a = new AsignacionTurno();
        a.setId(id);
        a.setUsuario(operario);
        a.setTurno(turno);
        a.setFecha(LocalDate.now());
        return a;
    }

    private Asistencia conEntradaHace(long minutos) {
        Asistencia a = new Asistencia();
        a.setUsuario(operario);
        a.setFecha(LocalDate.now());
        a.setHoraEntrada(LocalTime.now().minusMinutes(minutos));
        a.setAsignacion(asig);
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(operario, LocalDate.now())).thenReturn(List.of(a));
        return a;
    }

    // ---------- Con internet: botón "Marcar asistencia" + GPS ----------

    private ResponseEntity<?> marcar(String tipo, Double lat) {
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo(tipo);
        req.setLatitud(lat);
        req.setLongitud(lat == null ? null : LON_SEDE);
        return controller.registrarMarcacion(req, auth);
    }

    private ResponseEntity<?> marcarEntrada(Double lat) {
        return marcar("ENTRADA", lat);
    }

    private Asistencia asistenciaGuardada() {
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private String tipoIncidenciaRegistrada() {
        ArgumentCaptor<Incidencia> captor = ArgumentCaptor.forClass(Incidencia.class);
        verify(incidenciaRepository).save(captor.capture());
        return captor.getValue().getTipo();
    }

    @Test
    void entradaPuntualEnSuSedeGuardaSedeYAreaSinEscanearNada() {
        asignarTurnoIniciadoHace(-10); // empieza en 10 minutos: dentro de la ventana de 30 min previos

        ResponseEntity<?> res = marcarEntrada(LAT_SEDE);

        assertEquals(200, res.getStatusCode().value());
        Asistencia a = asistenciaGuardada();
        assertEquals("PUNTUAL", a.getEstado());
        assertEquals(sedeA, a.getSede());
        assertEquals(areaLimpiezaA, a.getArea());
        assertFalse(a.getEntradaSinConexion());
        verify(incidenciaRepository, never()).save(any());
    }

    @Test
    void entradaDespuesDelInicioEsTardanza() {
        asignarTurnoIniciadoHace(20);

        assertEquals(200, marcarEntrada(LAT_SEDE).getStatusCode().value());
        assertEquals("TARDANZA", asistenciaGuardada().getEstado());
    }

    @Test
    void marcacionFueraDeLaGeocercaSeRechaza() {
        asignarTurnoIniciadoHace(5);

        assertEquals(400, marcarEntrada(LAT_LEJOS).getStatusCode().value());
        assertEquals("FUERA_DE_RANGO", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void sinUbicacionGpsSeRechaza() {
        asignarTurnoIniciadoHace(5);

        assertEquals(400, marcarEntrada(null).getStatusCode().value());
        assertEquals("SIN_UBICACION", tipoIncidenciaRegistrada());
    }

    @Test
    void conAreasEnDosSedesSeUsaLaMasCercana() {
        Area jardinesB = area(20L, "Jardines", sedeB);
        operario.getAreas().add(jardinesB);
        asignarTurnoIniciadoHace(5);

        assertEquals(200, marcarEntrada(LAT_LEJOS).getStatusCode().value());
        Asistencia a = asistenciaGuardada();
        assertEquals(sedeB, a.getSede());
        assertEquals(jardinesB, a.getArea());
    }

    @Test
    void trabajadorSinAreaNoPuedeMarcar() {
        operario.getAreas().clear();
        asignarTurnoIniciadoHace(5);

        assertEquals(400, marcarEntrada(LAT_SEDE).getStatusCode().value());
        assertEquals("SIN_AREA", tipoIncidenciaRegistrada());
    }

    @Test
    void areaDeReemplazoDelDiaTienePrioridad() {
        asignarTurnoIniciadoHace(5);
        asig.setAreaOverride(area(20L, "Jardines", sedeB));

        assertEquals(400, marcarEntrada(LAT_SEDE).getStatusCode().value()); // en su sede fija ya no vale
        assertEquals(200, marcarEntrada(LAT_LEJOS).getStatusCode().value());
    }

    @Test
    void entradaDemasiadoAnticipadaSeRechaza() {
        asignarTurnoIniciadoHace(-90); // empieza en 1 h 30 min

        assertEquals(400, marcarEntrada(LAT_SEDE).getStatusCode().value());
        assertEquals("MARCACION_ANTICIPADA", tipoIncidenciaRegistrada());
    }

    @Test
    void sedeSinCoordenadasNoPermiteMarcar() {
        sedeA.setLatitud(null);
        sedeA.setLongitud(null);
        asignarTurnoIniciadoHace(5);

        assertEquals(400, marcarEntrada(LAT_SEDE).getStatusCode().value());
        assertEquals("SEDE_SIN_GEOCERCA", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void salidaAntesDelFinDelTurnoSeRegistraConIncidencia() {
        asignarTurnoIniciadoHace(60); // turno de 4 h: aún faltan 3 h
        Asistencia conEntrada = conEntradaHace(60);

        assertEquals(200, marcar("SALIDA", LAT_SEDE).getStatusCode().value());
        assertNotNull(conEntrada.getHoraSalida());
        assertEquals("SALIDA_ANTICIPADA", tipoIncidenciaRegistrada());
    }

    @Test
    void sinTurnoAsignadoSeRechaza() {
        assertEquals(400, marcarEntrada(LAT_SEDE).getStatusCode().value());
        assertEquals("SIN_TURNO", tipoIncidenciaRegistrada());
    }

    // ---------- QR impreso de la sede ----------

    @SuppressWarnings("unchecked")
    private String qrImpreso(long sedeId) {
        return (String) ((Map<String, Object>) controller.verQrSede(sedeId).getBody()).get("contenido");
    }

    @SuppressWarnings("unchecked")
    private String actualizarQr(long sedeId) {
        return (String) ((Map<String, Object>) controller.actualizarQrSede(sedeId).getBody()).get("contenido");
    }

    @Test
    void verQrCreaElCodigoUnaVezYLuegoDevuelveElMismo() {
        String primero = qrImpreso(1L);

        assertTrue(primero.startsWith("ASIS:1:"));
        assertEquals(primero, qrImpreso(1L));
        verify(sedeRepository, times(1)).save(sedeA);
    }

    @Test
    void actualizarQrCambiaElCodigo() {
        String viejo = qrImpreso(1L);

        assertNotEquals(viejo, actualizarQr(1L));
    }

    @Test
    void elCodigoDelQrNuncaSaleEnElJsonDeLaSede() throws Exception {
        for (String campo : List.of("codigoQr", "codigoQrAnterior", "qrActualizadoEn")) {
            assertTrue(Sede.class.getDeclaredField(campo).isAnnotationPresent(JsonIgnore.class), campo);
        }
    }

    // ---------- Sin internet: escaneo del QR impreso ----------

    private MarcacionRequest sinConexion(String tipo, String qr, long horaEscaneo) {
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo(tipo);
        req.setQrToken(qr);
        req.setLatitud(LAT_SEDE);
        req.setLongitud(LON_SEDE);
        req.setSinConexion(true);
        req.setHoraEscaneo(horaEscaneo);
        req.setHoraEnvio(System.currentTimeMillis());
        return req;
    }

    private static long haceMinutos(long minutos) {
        return System.currentTimeMillis() - minutos * 60_000;
    }

    private static LocalTime horaDe(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime();
    }

    @Test
    void entradaSinConexionConQrImpresoUsaLaHoraDelEscaneo() {
        asignarTurnoIniciadoHace(25);
        long hace20 = haceMinutos(20);

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrImpreso(1L), hace20), auth);

        assertEquals(200, res.getStatusCode().value());
        Asistencia a = asistenciaGuardada();
        assertEquals(horaDe(hace20).truncatedTo(ChronoUnit.SECONDS), a.getHoraEntrada().truncatedTo(ChronoUnit.SECONDS));
        assertTrue(a.getEntradaSinConexion());
        assertEquals("TARDANZA", a.getEstado());
        verify(incidenciaRepository, never()).save(any());
    }

    @Test
    void relojDelCelularDesfasadoSeCorrige() {
        asignarTurnoIniciadoHace(25);
        long hace20 = haceMinutos(20);
        long adelanto = Duration.ofHours(2).toMillis(); // el celular tiene la hora 2 h adelantada
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), hace20 + adelanto);
        req.setHoraEnvio(System.currentTimeMillis() + adelanto);

        assertEquals(200, controller.registrarMarcacion(req, auth).getStatusCode().value());
        long diferencia = Math.abs(Duration.between(horaDe(hace20), asistenciaGuardada().getHoraEntrada()).toSeconds());
        assertTrue(diferencia < 5, "diferencia: " + diferencia);
    }

    @Test
    void qrInventadoSeRechaza() {
        asignarTurnoIniciadoHace(5);
        qrImpreso(1L);

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", "ASIS:1:inventado", haceMinutos(1)), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void qrDeOtraSedeSeRechaza() {
        asignarTurnoIniciadoHace(5);

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrImpreso(2L), haceMinutos(1)), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("AREA_NO_ASIGNADA", tipoIncidenciaRegistrada());
    }

    @Test
    void qrReemplazadoYaNoSirve() {
        asignarTurnoIniciadoHace(5);
        String viejo = qrImpreso(1L);
        actualizarQr(1L);
        sedeA.setQrActualizadoEn(LocalDateTime.now().minusMinutes(10)); // se actualizó antes del escaneo

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", viejo, haceMinutos(1)), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void qrAnteriorValeSiSeEscaneoAntesDeActualizarlo() {
        asignarTurnoIniciadoHace(25);
        String viejo = qrImpreso(1L);
        actualizarQr(1L);
        sedeA.setQrActualizadoEn(LocalDateTime.now().minusMinutes(5)); // se actualizó hace 5 min

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", viejo, haceMinutos(20)), auth);

        assertEquals(200, res.getStatusCode().value());
    }

    @Test
    void sinConexionSinLasHorasDelCelularSeRechaza() {
        asignarTurnoIniciadoHace(5);
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(1));
        req.setHoraEscaneo(null);

        assertEquals(400, controller.registrarMarcacion(req, auth).getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionDeMasDeTresDiasSeRechaza() {
        asignarTurnoIniciadoHace(5);
        long hace4Dias = System.currentTimeMillis() - Duration.ofDays(4).toMillis();

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrImpreso(1L), hace4Dias), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("SIN_CONEXION_VENCIDA", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionConGpsFueraDeLaSedeSeRechaza() {
        asignarTurnoIniciadoHace(25);
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(20));
        req.setLatitud(LAT_LEJOS); // el GPS funciona sin internet: marcó con una foto del QR desde otro lugar

        assertEquals(400, controller.registrarMarcacion(req, auth).getStatusCode().value());
        assertEquals("FUERA_DE_RANGO", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionSinGpsSeRegistraConIncidencia() {
        asignarTurnoIniciadoHace(25);
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(20));
        req.setLatitud(null);
        req.setLongitud(null);

        assertEquals(200, controller.registrarMarcacion(req, auth).getStatusCode().value());
        assertEquals("SIN_CONEXION_SIN_GPS", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionMientrasOtrosMarcabanConInternetQuedaComoIncidencia() {
        asignarTurnoIniciadoHace(25);
        long hace20 = haceMinutos(20);
        Usuario companero = new Usuario("op2", "x", "Ana", "Ríos", "87654321", null);
        companero.setId(200L);
        Asistencia enLinea = new Asistencia();
        enLinea.setUsuario(companero);
        enLinea.setSede(sedeA);
        enLinea.setFecha(LocalDate.now());
        enLinea.setHoraEntrada(horaDe(hace20).plusMinutes(3));
        enLinea.setEntradaSinConexion(false);
        when(asistenciaRepository.findByFecha(LocalDate.now())).thenReturn(List.of(enLinea));

        assertEquals(200, controller.registrarMarcacion(sinConexion("ENTRADA", qrImpreso(1L), hace20), auth).getStatusCode().value());
        assertEquals("SIN_CONEXION_CON_RED", tipoIncidenciaRegistrada());
    }

    @Test
    void reenvioDeLaMismaMarcacionSinConexionNoDuplica() {
        asignarTurnoIniciadoHace(25);
        long hace20 = haceMinutos(20);
        String qr = qrImpreso(1L);
        assertEquals(200, controller.registrarMarcacion(sinConexion("ENTRADA", qr, hace20), auth).getStatusCode().value());
        Asistencia guardada = asistenciaGuardada();
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asig)).thenReturn(Optional.of(guardada));

        // El celular no recibió la respuesta y la envía otra vez
        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qr, hace20), auth);

        assertEquals(200, res.getStatusCode().value());
        verify(asistenciaRepository, times(1)).saveAndFlush(any());
    }

    @Test
    void salidaSinConexionAnteriorALaEntradaSeRechaza() {
        asignarTurnoIniciadoHace(40);
        Asistencia conEntrada = conEntradaHace(20);

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("SALIDA", qrImpreso(1L), haceMinutos(30)), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("SALIDA_ANTES_DE_ENTRADA", tipoIncidenciaRegistrada());
        assertNull(conEntrada.getHoraSalida());
    }

    @Test
    void entradaSinConexionReemplazaLaFaltaAutomatica() {
        asignarTurnoIniciadoHace(25);
        Asistencia falta = new Asistencia();
        falta.setUsuario(operario);
        falta.setFecha(LocalDate.now());
        falta.setEstado("FALTA");
        falta.setMotivoJustificacion("Inasistencia automática registrada por el sistema al concluir el turno.");
        falta.setAsignacion(asig);
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asig)).thenReturn(Optional.of(falta));

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(20)), auth);

        assertEquals(200, res.getStatusCode().value());
        assertEquals("TARDANZA", falta.getEstado());
        assertNull(falta.getMotivoJustificacion());
        assertEquals("SINCRONIZACION_TARDIA", tipoIncidenciaRegistrada());
    }

    // ---------- Varios turnos el mismo día (casos excepcionales) ----------

    @Test
    void conDosTurnosLaEntradaVaAlTurnoQueEstaEnCurso() {
        AsignacionTurno manana = turnoDeHoy(1L, 6 * 60, 4);  // empezó hace 6 h y ya terminó
        AsignacionTurno tarde = turnoDeHoy(2L, 5, 4);        // empezó hace 5 min
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(operario, LocalDate.now()))
                .thenReturn(List.of(manana, tarde));
        Asistencia mananaCerrada = new Asistencia();
        mananaCerrada.setHoraEntrada(LocalTime.now().minusHours(6));
        mananaCerrada.setHoraSalida(LocalTime.now().minusHours(2));
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(manana)).thenReturn(Optional.of(mananaCerrada));

        assertEquals(200, marcarEntrada(LAT_SEDE).getStatusCode().value());
        Asistencia a = asistenciaGuardada();
        assertSame(tarde, a.getAsignacion());
        assertEquals("TARDANZA", a.getEstado());
    }

    @Test
    void conDosTurnosLaSalidaCierraElTurnoAbierto() {
        AsignacionTurno manana = turnoDeHoy(1L, 6 * 60, 4);
        AsignacionTurno tarde = turnoDeHoy(2L, 60, 4);
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(operario, LocalDate.now()))
                .thenReturn(List.of(manana, tarde));
        Asistencia mananaCerrada = new Asistencia();
        mananaCerrada.setAsignacion(manana);
        mananaCerrada.setFecha(LocalDate.now());
        mananaCerrada.setHoraEntrada(LocalTime.now().minusHours(6));
        mananaCerrada.setHoraSalida(LocalTime.now().minusHours(2));
        Asistencia tardeAbierta = new Asistencia();
        tardeAbierta.setAsignacion(tarde);
        tardeAbierta.setFecha(LocalDate.now());
        tardeAbierta.setHoraEntrada(LocalTime.now().minusMinutes(60));
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(operario, LocalDate.now()))
                .thenReturn(List.of(mananaCerrada, tardeAbierta));

        assertEquals(200, marcar("SALIDA", LAT_SEDE).getStatusCode().value());
        assertNotNull(tardeAbierta.getHoraSalida());
        assertEquals(LocalTime.now().minusHours(2).getHour(), mananaCerrada.getHoraSalida().getHour());
    }
}
