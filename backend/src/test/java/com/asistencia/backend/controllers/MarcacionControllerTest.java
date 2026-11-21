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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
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
    private AsignacionTurno asig;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "qrSecret", "secreto-de-prueba");
        ReflectionTestUtils.setField(controller, "permitirTokensPrueba", false);
        ReflectionTestUtils.setField(controller, "maxDiasSinConexion", 7);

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
        when(asignacionRepository.findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(any(), any())).thenReturn(List.of());
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(any())).thenReturn(Optional.empty());
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(any(), any())).thenReturn(List.of());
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

    // Asistencias que el trabajador ya tiene hoy (para las salidas)
    private void asistenciasDeHoy(Asistencia... registros) {
        when(asistenciaRepository.findByUsuarioAndFechaOrderByIdAsc(operario, LocalDate.now())).thenReturn(List.of(registros));
    }

    @SuppressWarnings("unchecked")
    private String qrDeSede(long sedeId) {
        ResponseEntity<?> res = controller.obtenerQrDinamico(sedeId);
        return (String) ((Map<String, Object>) res.getBody()).get("token");
    }

    // QR generado por el kiosco en un instante dado (como lo hace sin internet)
    private String qrDeSedeEn(long sedeId, long timestamp) {
        String firma = (String) ReflectionTestUtils.invokeMethod(controller, "firmarQr", sedeId, timestamp);
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((sedeId + ":" + timestamp + ":" + firma).getBytes(StandardCharsets.UTF_8));
    }

    private MarcacionRequest sinConexion(String tipo, String token, long horaEscaneo) {
        MarcacionRequest req = new MarcacionRequest();
        req.setTipo(tipo);
        req.setQrToken(token);
        req.setLatitud(LAT_SEDE);
        req.setLongitud(LON_SEDE);
        req.setSinConexion(true);
        req.setHoraEscaneo(horaEscaneo);
        req.setHoraEnvio(System.currentTimeMillis());
        return req;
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
        asig.setAreaOverride(areaB);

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

        ResponseEntity<?> res = marcarEntrada(qrDeSedeEn(1L, hace2Min), LAT_SEDE);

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
        conEntrada.setAsignacion(asig);
        asistenciasDeHoy(conEntrada);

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

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("SIN_TURNO", tipoIncidenciaRegistrada());
    }

    // ---------- Kiosco y marcación sin conexión ----------

    @Test
    @SuppressWarnings("unchecked")
    void qrFirmadoPorElKioscoConSuClaveEsValido() throws Exception {
        asignarTurnoIniciadoHace(5);
        // El kiosco recibe solo la clave de su sede y firma el QR por su cuenta (igual que en el navegador)
        Map<String, Object> resp = (Map<String, Object>) controller.obtenerClaveKiosco(1L).getBody();
        String clave = (String) resp.get("clave");
        long ts = System.currentTimeMillis();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String firma = HexFormat.of().formatHex(mac.doFinal(("1:" + ts).getBytes(StandardCharsets.UTF_8)));
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(("1:" + ts + ":" + firma).getBytes(StandardCharsets.UTF_8));

        assertEquals(200, marcarEntrada(token, LAT_SEDE).getStatusCode().value());
        assertNotEquals("secreto-de-prueba", clave);
    }

    @Test
    void firmaCoincideConLaDelKioscoEnElNavegador() {
        // Mismo caso calculado con firmarQrKiosco() del frontend (Web Crypto) y secreto "secreto-de-prueba"
        String tokenDelNavegador = "MToxNzAwMDAwMDAwMTIzOjQ1MTE5NzE0NmM2NzNkY2EwYzAzY2MxNmVmNjM1ODcyNzcwNDAxOWJmYmQwMmJhMDU1ZDJiYmEzODJiMWU0OGU";

        assertEquals(tokenDelNavegador, qrDeSedeEn(1L, 1700000000123L));
    }

    @Test
    void claveDeUnaSedeNoSirveParaOtra() {
        asignarTurnoIniciadoHace(5);
        long ts = System.currentTimeMillis();
        String firmaSede2 = (String) ReflectionTestUtils.invokeMethod(controller, "firmarQr", 2L, ts);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(("1:" + ts + ":" + firmaSede2).getBytes(StandardCharsets.UTF_8));

        assertEquals(400, marcarEntrada(token, LAT_SEDE).getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void entradaSinConexionUsaLaHoraDelQr() {
        asignarTurnoIniciadoHace(25);
        long hace20Min = System.currentTimeMillis() - 20 * 60_000;

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrDeSedeEn(1L, hace20Min), hace20Min + 5_000), auth);

        assertEquals(200, res.getStatusCode().value());
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository).saveAndFlush(captor.capture());
        LocalTime horaQr = Instant.ofEpochMilli(hace20Min).atZone(ZoneId.systemDefault()).toLocalTime();
        assertEquals(horaQr, captor.getValue().getHoraEntrada());
        assertTrue(captor.getValue().getEntradaSinConexion());
        assertEquals("TARDANZA", captor.getValue().getEstado());
        verify(incidenciaRepository, never()).save(any());
    }

    @Test
    void qrViejoEnviadoEnLineaSeRechaza() {
        asignarTurnoIniciadoHace(25);
        String qrViejo = qrDeSedeEn(1L, System.currentTimeMillis() - 20 * 60_000);

        assertEquals(400, marcarEntrada(qrViejo, LAT_SEDE).getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void qrSinConexionDeMasDeSieteDiasSeRechaza() {
        asignarTurnoIniciadoHace(5);
        long hace8Dias = System.currentTimeMillis() - Duration.ofDays(8).toMillis();

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrDeSedeEn(1L, hace8Dias), hace8Dias), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_INVALIDO", tipoIncidenciaRegistrada());
    }

    @Test
    void reenvioDeLaMismaMarcacionSinConexionNoDuplica() {
        asignarTurnoIniciadoHace(25);
        long hace20Min = System.currentTimeMillis() - 20 * 60_000;
        String token = qrDeSedeEn(1L, hace20Min);
        assertEquals(200, controller.registrarMarcacion(sinConexion("ENTRADA", token, hace20Min), auth).getStatusCode().value());
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository).saveAndFlush(captor.capture());
        when(asistenciaRepository.findFirstByAsignacionOrderByIdAsc(asig)).thenReturn(Optional.of(captor.getValue()));

        // El celular no recibió la respuesta y la envía otra vez
        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", token, hace20Min), auth);

        assertEquals(200, res.getStatusCode().value());
        verify(asistenciaRepository, times(1)).saveAndFlush(any());
    }

    @Test
    void salidaSinConexionConQrAnteriorALaEntradaSeRechaza() {
        asignarTurnoIniciadoHace(40);
        Asistencia conEntrada = new Asistencia();
        conEntrada.setUsuario(operario);
        conEntrada.setFecha(LocalDate.now());
        conEntrada.setHoraEntrada(LocalTime.now().minusMinutes(20));
        conEntrada.setAsignacion(asig);
        asistenciasDeHoy(conEntrada);
        long hace30Min = System.currentTimeMillis() - 30 * 60_000;

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("SALIDA", qrDeSedeEn(1L, hace30Min), hace30Min), auth);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("QR_REUTILIZADO", tipoIncidenciaRegistrada());
        assertNull(conEntrada.getHoraSalida());
    }

    @Test
    void qrEscaneadoMuchoDespuesDeGenerarseQuedaComoIncidencia() {
        asignarTurnoIniciadoHace(25);
        long hace20Min = System.currentTimeMillis() - 20 * 60_000;
        // El celular dice haberlo escaneado recién: se usó una foto del QR de hace 20 minutos
        long ahora = System.currentTimeMillis();

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrDeSedeEn(1L, hace20Min), ahora), auth);

        assertEquals(200, res.getStatusCode().value());
        assertEquals("SIN_CONEXION_DESFASE", tipoIncidenciaRegistrada());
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
        long hace20Min = System.currentTimeMillis() - 20 * 60_000;

        ResponseEntity<?> res = controller.registrarMarcacion(sinConexion("ENTRADA", qrDeSedeEn(1L, hace20Min), hace20Min), auth);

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

        ResponseEntity<?> res = marcarEntrada(qrDeSede(1L), LAT_SEDE);

        assertEquals(200, res.getStatusCode().value());
        ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
        verify(asistenciaRepository).saveAndFlush(captor.capture());
        assertSame(tarde, captor.getValue().getAsignacion());
        assertEquals("TARDANZA", captor.getValue().getEstado());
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
        asistenciasDeHoy(mananaCerrada, tardeAbierta);

        MarcacionRequest salida = new MarcacionRequest();
        salida.setTipo("SALIDA");
        salida.setQrToken(qrDeSede(1L));
        salida.setLatitud(LAT_SEDE);
        salida.setLongitud(LON_SEDE);
        ResponseEntity<?> res = controller.registrarMarcacion(salida, auth);

        assertEquals(200, res.getStatusCode().value());
        assertNotNull(tardeAbierta.getHoraSalida());
        assertEquals(LocalTime.now().minusHours(2).getHour(), mananaCerrada.getHoraSalida().getHour());
    }
}
