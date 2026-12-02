package com.asistencia.backend.services;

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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Validaciones de la marcación sin base de datos (los repositorios se simulan con Mockito):
 * con internet, botón + geocerca GPS (RF13); sin internet, QR impreso de la sede. También RF12 (rango
 * horario), RF14 (incidencias) y la validación del área asignada.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MarcacionServiceTest {

    // Coordenadas de referencia (Tarapoto) y un punto a ~1 km
    private static final double LAT_SEDE = -6.4876;
    private static final double LON_SEDE = -76.3653;
    private static final double LAT_LEJOS = -6.4966;

    @Mock UsuarioRepository usuarioRepository;
    @Mock AsignacionTurnoRepository asignacionRepository;
    @Mock AsistenciaRepository asistenciaRepository;
    @Mock IncidenciaRepository incidenciaRepository;
    @Mock SedeRepository sedeRepository;

    // Hora fija (mediodía): los casos no dependen de la hora a la que corren las pruebas. Antes, pasada la
    // medianoche "un turno que empezó hace una hora" caía en el día anterior y algunas pruebas fallaban.
    private static final Clock reloj = Clock.fixed(
            LocalDateTime.of(2026, 11, 10, 12, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());

    private QrSedeService qr;
    private MarcacionService servicio;
    private Usuario operario;
    private Sede sedeA;
    private Sede sedeB;
    private Area areaLimpiezaA;
    private AsignacionTurno asig;

    @BeforeEach
    void setUp() {
        qr = new QrSedeService(sedeRepository, reloj);
        servicio = new MarcacionService(usuarioRepository, asignacionRepository, asistenciaRepository,
                incidenciaRepository, qr, 3, 12, reloj);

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
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(operario, LocalDate.now(reloj))).thenReturn(List.of(asig));
    }

    private AsignacionTurno turnoDeHoy(long id, long minutosDesdeInicio, int horas) {
        Turno turno = new Turno();
        turno.setId(id);
        turno.setNombre("Turno " + id);
        LocalTime inicio = LocalTime.now(reloj).minusMinutes(minutosDesdeInicio).withSecond(0).withNano(0);
        turno.setHoraInicio(inicio);
        turno.setHoraFin(inicio.plusHours(horas));
        AsignacionTurno a = new AsignacionTurno();
        a.setId(id);
        a.setUsuario(operario);
        a.setTurno(turno);
        a.setFecha(LocalDate.now(reloj));
        return a;
    }

    private Asistencia conEntradaHace(long minutos) {
        Asistencia a = new Asistencia();
        a.setUsuario(operario);
        a.setFecha(LocalDate.now(reloj));
        a.setHoraEntrada(LocalTime.now(reloj).minusMinutes(minutos));
        a.setAsignacion(asig);
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(operario, LocalDate.now(reloj))).thenReturn(List.of(a));
        return a;
    }

    // ---------- Con internet: botón "Marcar asistencia" + GPS ----------

    private MarcacionService.Resultado marcar(String tipo, Double lat) {
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo(tipo);
        req.setLatitud(lat);
        req.setLongitud(lat == null ? null : LON_SEDE);
        return servicio.registrar("op1", req);
    }

    private MarcacionService.Resultado marcarEntrada(Double lat) {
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

        MarcacionService.Resultado res = marcarEntrada(LAT_SEDE);

        assertTrue(res.aceptada());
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

        assertTrue(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("TARDANZA", asistenciaGuardada().getEstado());
    }

    @Test
    void marcacionFueraDeLaGeocercaSeRechaza() {
        asignarTurnoIniciadoHace(5);

        assertFalse(marcarEntrada(LAT_LEJOS).aceptada());
        assertEquals("FUERA_DE_RANGO", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void sinUbicacionGpsSeRechaza() {
        asignarTurnoIniciadoHace(5);

        assertFalse(marcarEntrada(null).aceptada());
        assertEquals("SIN_UBICACION", tipoIncidenciaRegistrada());
    }

    @Test
    void conAreasEnDosSedesSeUsaLaMasCercana() {
        Area jardinesB = area(20L, "Jardines", sedeB);
        operario.getAreas().add(jardinesB);
        asignarTurnoIniciadoHace(5);

        assertTrue(marcarEntrada(LAT_LEJOS).aceptada());
        Asistencia a = asistenciaGuardada();
        assertEquals(sedeB, a.getSede());
        assertEquals(jardinesB, a.getArea());
    }

    @Test
    void trabajadorSinAreaNoPuedeMarcar() {
        operario.getAreas().clear();
        asignarTurnoIniciadoHace(5);

        assertFalse(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("SIN_AREA", tipoIncidenciaRegistrada());
    }

    @Test
    void areaDeReemplazoDelDiaTienePrioridad() {
        asignarTurnoIniciadoHace(5);
        asig.setAreaOverride(area(20L, "Jardines", sedeB));

        assertFalse(marcarEntrada(LAT_SEDE).aceptada()); // en su sede fija ya no vale
        assertTrue(marcarEntrada(LAT_LEJOS).aceptada());
    }

    @Test
    void entradaDemasiadoAnticipadaSeRechaza() {
        asignarTurnoIniciadoHace(-90); // empieza en 1 h 30 min

        assertFalse(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("MARCACION_ANTICIPADA", tipoIncidenciaRegistrada());
    }

    @Test
    void sedeSinCoordenadasNoPermiteMarcar() {
        sedeA.setLatitud(null);
        sedeA.setLongitud(null);
        asignarTurnoIniciadoHace(5);

        assertFalse(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("SEDE_SIN_GEOCERCA", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void salidaAntesDelFinDelTurnoSeRegistraConIncidencia() {
        asignarTurnoIniciadoHace(60); // turno de 4 h: aún faltan 3 h
        Asistencia conEntrada = conEntradaHace(60);

        assertTrue(marcar("SALIDA", LAT_SEDE).aceptada());
        assertNotNull(conEntrada.getHoraSalida());
        assertEquals("SALIDA_ANTICIPADA", tipoIncidenciaRegistrada());
    }

    @Test
    void sinTurnoAsignadoSeRechaza() {
        assertFalse(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("SIN_TURNO", tipoIncidenciaRegistrada());
    }

    // ---------- QR impreso de la sede ----------

    private String qrImpreso(long sedeId) {
        return (String) qr.ver(sedeId).orElseThrow().get("contenido");
    }

    private String actualizarQr(long sedeId) {
        return (String) qr.actualizar(sedeId).orElseThrow().get("contenido");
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
        req.setHoraEnvio(reloj.millis());
        return req;
    }

    private static long haceMinutos(long minutos) {
        return reloj.millis() - minutos * 60_000;
    }

    private static LocalTime horaDe(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime();
    }

    @Test
    void entradaSinConexionConQrImpresoUsaLaHoraDelEscaneo() {
        asignarTurnoIniciadoHace(25);
        long hace20 = haceMinutos(20);

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", qrImpreso(1L), hace20));

        assertTrue(res.aceptada());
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
        req.setHoraEnvio(reloj.millis() + adelanto);

        assertTrue(servicio.registrar("op1", req).aceptada());
        long diferencia = Math.abs(Duration.between(horaDe(hace20), asistenciaGuardada().getHoraEntrada()).toSeconds());
        assertTrue(diferencia < 5, "diferencia: " + diferencia);
    }

    @Test
    void qrInventadoSeRechaza() {
        asignarTurnoIniciadoHace(5);
        qrImpreso(1L);

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", "ASIS:1:inventado", haceMinutos(1)));

        assertFalse(res.aceptada());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void qrDeOtraSedeSeRechaza() {
        asignarTurnoIniciadoHace(5);

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", qrImpreso(2L), haceMinutos(1)));

        assertFalse(res.aceptada());
        assertEquals("AREA_NO_ASIGNADA", tipoIncidenciaRegistrada());
    }

    @Test
    void qrReemplazadoYaNoSirve() {
        asignarTurnoIniciadoHace(5);
        String viejo = qrImpreso(1L);
        actualizarQr(1L);
        sedeA.setQrActualizadoEn(LocalDateTime.now(reloj).minusMinutes(10)); // se actualizó antes del escaneo

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", viejo, haceMinutos(1)));

        assertFalse(res.aceptada());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void qrAnteriorValeSiSeEscaneoAntesDeActualizarlo() {
        asignarTurnoIniciadoHace(25);
        String viejo = qrImpreso(1L);
        actualizarQr(1L);
        sedeA.setQrActualizadoEn(LocalDateTime.now(reloj).minusMinutes(5)); // se actualizó hace 5 min

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", viejo, haceMinutos(20)));

        assertTrue(res.aceptada());
    }

    @Test
    void sinConexionSinLasHorasDelCelularSeRechaza() {
        asignarTurnoIniciadoHace(5);
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(1));
        req.setHoraEscaneo(null);

        assertFalse(servicio.registrar("op1", req).aceptada());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionDeMasDeTresDiasSeRechaza() {
        asignarTurnoIniciadoHace(5);
        long hace4Dias = reloj.millis() - Duration.ofDays(4).toMillis();

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", qrImpreso(1L), hace4Dias));

        assertFalse(res.aceptada());
        assertEquals("SIN_CONEXION_VENCIDA", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionConGpsFueraDeLaSedeSeRechaza() {
        asignarTurnoIniciadoHace(25);
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(20));
        req.setLatitud(LAT_LEJOS); // el GPS funciona sin internet: marcó con una foto del QR desde otro lugar

        assertFalse(servicio.registrar("op1", req).aceptada());
        assertEquals("FUERA_DE_RANGO", tipoIncidenciaRegistrada());
    }

    @Test
    void sinConexionSinGpsSeRegistraConIncidencia() {
        asignarTurnoIniciadoHace(25);
        MarcacionRequest req = sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(20));
        req.setLatitud(null);
        req.setLongitud(null);

        assertTrue(servicio.registrar("op1", req).aceptada());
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
        enLinea.setFecha(LocalDate.now(reloj));
        enLinea.setHoraEntrada(horaDe(hace20).plusMinutes(3));
        enLinea.setEntradaSinConexion(false);
        when(asistenciaRepository.findByFecha(LocalDate.now(reloj))).thenReturn(List.of(enLinea));

        assertTrue(servicio.registrar("op1", sinConexion("ENTRADA", qrImpreso(1L), hace20)).aceptada());
        assertEquals("SIN_CONEXION_CON_RED", tipoIncidenciaRegistrada());
    }

    @Test
    void reenvioDeLaMismaMarcacionSinConexionNoDuplica() {
        asignarTurnoIniciadoHace(25);
        long hace20 = haceMinutos(20);
        String qr = qrImpreso(1L);
        assertTrue(servicio.registrar("op1", sinConexion("ENTRADA", qr, hace20)).aceptada());
        Asistencia guardada = asistenciaGuardada();
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asig)).thenReturn(Optional.of(guardada));

        // El celular no recibió la respuesta y la envía otra vez
        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", qr, hace20));

        assertTrue(res.aceptada());
        verify(asistenciaRepository, times(1)).saveAndFlush(any());
    }

    @Test
    void salidaSinConexionAnteriorALaEntradaSeRechaza() {
        asignarTurnoIniciadoHace(40);
        Asistencia conEntrada = conEntradaHace(20);

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("SALIDA", qrImpreso(1L), haceMinutos(30)));

        assertFalse(res.aceptada());
        assertEquals("SALIDA_ANTES_DE_ENTRADA", tipoIncidenciaRegistrada());
        assertNull(conEntrada.getHoraSalida());
    }

    @Test
    void entradaSinConexionReemplazaLaFaltaAutomatica() {
        asignarTurnoIniciadoHace(25);
        Asistencia falta = new Asistencia();
        falta.setUsuario(operario);
        falta.setFecha(LocalDate.now(reloj));
        falta.setEstado("FALTA");
        falta.setMotivoJustificacion("Inasistencia automática registrada por el sistema al concluir el turno.");
        falta.setAsignacion(asig);
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asig)).thenReturn(Optional.of(falta));

        MarcacionService.Resultado res = servicio.registrar("op1", sinConexion("ENTRADA", qrImpreso(1L), haceMinutos(20)));

        assertTrue(res.aceptada());
        assertEquals("TARDANZA", falta.getEstado());
        assertNull(falta.getMotivoJustificacion());
        assertEquals("SINCRONIZACION_TARDIA", tipoIncidenciaRegistrada());
    }

    // ---------- Día justificado, tolerancia de la sede y un celular por trabajador ----------

    @Test
    void enUnDiaDeVacacionesNoPuedeMarcar() {
        asignarTurnoIniciadoHace(5);
        Asistencia vacaciones = new Asistencia();
        vacaciones.setUsuario(operario);
        vacaciones.setFecha(LocalDate.now(reloj));
        vacaciones.setEstado("JUSTIFICADO");
        vacaciones.setTipoAusencia("V");
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(operario, LocalDate.now(reloj))).thenReturn(List.of(vacaciones));

        MarcacionService.Resultado res = marcarEntrada(LAT_SEDE);

        assertFalse(res.aceptada());
        assertTrue(res.mensaje().contains("vacaciones"), res.mensaje());
        assertEquals("MARCACION_EN_DIA_JUSTIFICADO", tipoIncidenciaRegistrada());
        verify(asistenciaRepository, never()).saveAndFlush(any());
    }

    @Test
    void justificacionLigadaAlTurnoTampocoSePisa() {
        asignarTurnoIniciadoHace(5);
        Asistencia descansoMedico = new Asistencia();
        descansoMedico.setEstado("JUSTIFICADO");
        descansoMedico.setTipoAusencia("DM");
        descansoMedico.setAsignacion(asig);
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asig)).thenReturn(Optional.of(descansoMedico));

        assertFalse(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("JUSTIFICADO", descansoMedico.getEstado());
        assertNull(descansoMedico.getHoraEntrada());
    }

    @Test
    void dentroDeLaToleranciaDeLaSedeEsPuntual() {
        sedeA.setToleranciaMinutos(10);
        asignarTurnoIniciadoHace(7);

        assertTrue(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("PUNTUAL", asistenciaGuardada().getEstado());
    }

    @Test
    void pasadaLaToleranciaEsTardanza() {
        sedeA.setToleranciaMinutos(5);
        asignarTurnoIniciadoHace(7);

        assertTrue(marcarEntrada(LAT_SEDE).aceptada());
        assertEquals("TARDANZA", asistenciaGuardada().getEstado());
    }

    @Test
    void unCelularNoPuedeMarcarPorOtroTrabajador() {
        asignarTurnoIniciadoHace(5);
        Usuario companero = new Usuario("op2", "x", "Ana", "Ríos", "87654321", null);
        companero.setId(200L);
        Asistencia deAna = new Asistencia();
        deAna.setUsuario(companero);
        deAna.setFecha(LocalDate.now(reloj));
        deAna.setHoraEntrada(LocalTime.now(reloj).minusMinutes(6)); // Ana marcó hace 6 minutos con este celular
        deAna.setDispositivoEntrada("cel-123");
        when(asistenciaRepository.marcadasConDispositivoPorOtros(eq("cel-123"), eq(operario), any())).thenReturn(List.of(deAna));
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo("ENTRADA");
        req.setLatitud(LAT_SEDE);
        req.setLongitud(LON_SEDE);
        req.setDispositivo("cel-123");

        MarcacionService.Resultado res = servicio.registrar("op1", req);

        assertFalse(res.aceptada());
        assertEquals("DISPOSITIVO_COMPARTIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void elCelularSeGuardaConLaMarcacion() {
        asignarTurnoIniciadoHace(5);
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo("ENTRADA");
        req.setLatitud(LAT_SEDE);
        req.setLongitud(LON_SEDE);
        req.setDispositivo("cel-123");

        assertTrue(servicio.registrar("op1", req).aceptada());
        assertEquals("cel-123", asistenciaGuardada().getDispositivoEntrada());
    }

    // ---------- Varios turnos el mismo día (casos excepcionales) ----------

    @Test
    void conDosTurnosLaEntradaVaAlTurnoQueEstaEnCurso() {
        AsignacionTurno manana = turnoDeHoy(1L, 6 * 60, 4);  // empezó hace 6 h y ya terminó
        AsignacionTurno tarde = turnoDeHoy(2L, 5, 4);        // empezó hace 5 min
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(operario, LocalDate.now(reloj)))
                .thenReturn(List.of(manana, tarde));
        Asistencia mananaCerrada = new Asistencia();
        mananaCerrada.setHoraEntrada(LocalTime.now(reloj).minusHours(6));
        mananaCerrada.setHoraSalida(LocalTime.now(reloj).minusHours(2));
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(manana)).thenReturn(Optional.of(mananaCerrada));

        assertTrue(marcarEntrada(LAT_SEDE).aceptada());
        Asistencia a = asistenciaGuardada();
        assertSame(tarde, a.getAsignacion());
        assertEquals("TARDANZA", a.getEstado());
    }

    @Test
    void conDosTurnosLaSalidaCierraElTurnoAbierto() {
        AsignacionTurno manana = turnoDeHoy(1L, 6 * 60, 4);
        AsignacionTurno tarde = turnoDeHoy(2L, 60, 4);
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(operario, LocalDate.now(reloj)))
                .thenReturn(List.of(manana, tarde));
        Asistencia mananaCerrada = new Asistencia();
        mananaCerrada.setAsignacion(manana);
        mananaCerrada.setFecha(LocalDate.now(reloj));
        mananaCerrada.setHoraEntrada(LocalTime.now(reloj).minusHours(6));
        mananaCerrada.setHoraSalida(LocalTime.now(reloj).minusHours(2));
        Asistencia tardeAbierta = new Asistencia();
        tardeAbierta.setAsignacion(tarde);
        tardeAbierta.setFecha(LocalDate.now(reloj));
        tardeAbierta.setHoraEntrada(LocalTime.now(reloj).minusMinutes(60));
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(operario, LocalDate.now(reloj)))
                .thenReturn(List.of(mananaCerrada, tardeAbierta));

        assertTrue(marcar("SALIDA", LAT_SEDE).aceptada());
        assertNotNull(tardeAbierta.getHoraSalida());
        assertEquals(LocalTime.now(reloj).minusHours(2).getHour(), mananaCerrada.getHoraSalida().getHour());
    }
}
