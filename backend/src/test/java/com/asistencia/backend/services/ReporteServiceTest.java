package com.asistencia.backend.services;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.Turno;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.payload.response.ReporteTareoDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cálculo del tareo con datos armados a mano (sin base de datos). Mes de prueba: noviembre 2026,
 * "hoy" = 20/11/2026 a las 12:00. Turno de 07:00 a 15:00 (8 h).
 */
class ReporteServiceTest {

    private static final YearMonth MES = YearMonth.of(2026, 11);
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 20, 12, 0);

    private Usuario trabajador;
    private Turno manana;
    private Turno noche;
    private final List<AsignacionTurno> asignaciones = new ArrayList<>();
    private final List<Asistencia> asistencias = new ArrayList<>();
    private final Set<LocalDate> feriados = new HashSet<>();
    private long ids = 1;

    @BeforeEach
    void setUp() {
        trabajador = new Usuario("op1", "x", "Ana", "Pérez Ruiz", "12345678", null);
        trabajador.setId(1L);
        manana = turno(1L, "Mañana", 7, 15);
        noche = turno(2L, "Noche", 19, 7);
    }

    private Turno turno(Long id, String nombre, int desde, int hasta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(nombre);
        t.setHoraInicio(LocalTime.of(desde, 0));
        t.setHoraFin(LocalTime.of(hasta, 0));
        return t;
    }

    private AsignacionTurno asignar(int dia, Turno turno) {
        AsignacionTurno a = new AsignacionTurno();
        a.setId(ids++);
        a.setUsuario(trabajador);
        a.setTurno(turno);
        a.setFecha(MES.atDay(dia));
        asignaciones.add(a);
        return a;
    }

    private Asistencia marcar(AsignacionTurno asig, String entrada, String salida) {
        Asistencia a = new Asistencia();
        a.setId(ids++);
        a.setUsuario(trabajador);
        a.setFecha(asig.getFecha());
        a.setAsignacion(asig);
        a.setHoraEntrada(LocalTime.parse(entrada));
        a.setHoraSalida(salida == null ? null : LocalTime.parse(salida));
        a.setEstado("PUNTUAL");
        asistencias.add(a);
        return a;
    }

    private Asistencia ausenciaDia(int dia, String tipo) {
        Asistencia a = new Asistencia();
        a.setId(ids++);
        a.setUsuario(trabajador);
        a.setFecha(MES.atDay(dia));
        a.setEstado("JUSTIFICADO");
        a.setTipoAusencia(tipo);
        asistencias.add(a);
        return a;
    }

    private ReporteTareoDTO calcular() {
        return ReporteService.calcularTareo(MES, List.of(trabajador), asignaciones, asistencias, feriados,
                Map.of(1L, "Obs. de prueba"), AHORA).get(0);
    }

    private String dia(ReporteTareoDTO t, int dia) {
        return t.getDias().get(dia - 1);
    }

    @Test
    void diaTrabajadoCuentaHorasTardanzaYExtras() {
        marcar(asignar(2, manana), "07:10", "16:00"); // 10 min tarde, 8 h 50 min trabajadas

        ReporteTareoDTO t = calcular();

        assertEquals("1", dia(t, 2));
        assertEquals(1, t.getDiasLaborados());
        assertEquals(1, t.getTardanzas());
        assertEquals(10, t.getTotalMinutosTardanza());
        assertEquals(8.0, t.getHorasEsperadas());
        assertEquals(8.83, t.getHorasTrabajadasReal());
        assertEquals(0.83, t.getHorasExtras());
        assertEquals("Obs. de prueba", t.getObservacion());
    }

    @Test
    void turnoVencidoSinMarcarEsFaltaYDiaSinTurnoEsDescanso() {
        asignar(3, manana);

        ReporteTareoDTO t = calcular();

        assertEquals("0", dia(t, 3));
        assertEquals(1, t.getFaltas());
        assertEquals("2", dia(t, 4), "día pasado sin turno = descanso");
        assertEquals("", dia(t, 21), "días futuros quedan vacíos");
        assertEquals("", dia(t, 20), "hoy aún puede marcar");
    }

    @Test
    void vacacionesNoSonFaltaAunqueTengaTurno() {
        asignar(5, manana);
        ausenciaDia(5, "V");
        ausenciaDia(6, "V"); // sin turno ese día

        ReporteTareoDTO t = calcular();

        assertEquals("V", dia(t, 5));
        assertEquals("V", dia(t, 6));
        assertEquals(0, t.getFaltas());
        assertEquals(2, t.getJustificados());
    }

    @Test
    void feriadoSinMarcarEsFeriadoGozadoYNoFalta() {
        feriados.add(MES.atDay(1));
        asignar(1, manana);

        ReporteTareoDTO t = calcular();

        assertEquals("F", dia(t, 1));
        assertEquals(0, t.getFaltas());
        assertEquals(0.0, t.getHorasEsperadas());
    }

    @Test
    void feriadoTrabajadoCuentaComoLaborado() {
        feriados.add(MES.atDay(1));
        marcar(asignar(1, manana), "06:55", "15:00");

        ReporteTareoDTO t = calcular();

        assertEquals("1", dia(t, 1));
        assertEquals(1, t.getDiasLaborados());
    }

    @Test
    void supervisorPuedeMarcarFaltaEnUnFeriado() {
        feriados.add(MES.atDay(1));
        AsignacionTurno asig = asignar(1, manana);
        Asistencia falta = new Asistencia();
        falta.setId(ids++);
        falta.setUsuario(trabajador);
        falta.setFecha(asig.getFecha());
        falta.setAsignacion(asig);
        falta.setEstado("FALTA");
        asistencias.add(falta);

        ReporteTareoDTO t = calcular();

        assertEquals("0", dia(t, 1));
        assertEquals(1, t.getFaltas());
    }

    @Test
    void dosTurnosElMismoDiaSeCuentanPorSeparado() {
        marcar(asignar(9, manana), "07:00", "15:00");
        asignar(9, noche); // no vino al turno noche

        ReporteTareoDTO t = calcular();

        assertEquals(2, t.getDiasAsignados());
        assertEquals(1, t.getDiasAsistidos());
        assertEquals(1, t.getFaltas());
        assertEquals("1", dia(t, 9), "con un turno trabajado el día cuenta como laborado");
        assertEquals(1, t.getDiasLaborados());
    }

    @Test
    void turnoNocturnoCuentaLasHorasQueCruzanLaMedianoche() {
        marcar(asignar(10, noche), "19:00", "07:30");

        ReporteTareoDTO t = calcular();

        assertEquals(12.5, t.getHorasTrabajadasReal());
        assertEquals(0.5, t.getHorasExtras());
    }

    @Test
    void diasAnterioresAlIngresoQuedanVacios() {
        trabajador.setFechaIngreso(MES.atDay(15));

        ReporteTareoDTO t = calcular();

        assertEquals("", dia(t, 14));
        assertEquals("2", dia(t, 15));
    }

    @Test
    void justificadoSinTipoSaleComoJ() {
        asignar(12, manana);
        ausenciaDia(12, null);

        assertEquals("J", dia(calcular(), 12));
    }

    @Test
    void elAdministradorNoEsTrabajadorYNoEntraAlTareo() {
        Usuario admin = new Usuario("admin", "x", "Administrador", "Principal", "00000000", null);
        admin.setRoles(new HashSet<>(Set.of(new com.asistencia.backend.models.Rol("ROLE_ADMIN"))));

        assertTrue(ReporteService.esAdministrador(admin));
        assertFalse(ReporteService.esAdministrador(trabajador));
    }

    @Test
    void laToleranciaDeLaSedeNoCuentaComoTardanza() {
        Turno turno = new Turno();
        turno.setHoraInicio(LocalTime.of(7, 0));
        turno.setHoraFin(LocalTime.of(15, 0));
        com.asistencia.backend.models.Sede sede = new com.asistencia.backend.models.Sede();
        sede.setToleranciaMinutos(10);
        Asistencia a = new Asistencia();
        a.setSede(sede);

        a.setHoraEntrada(LocalTime.of(7, 10));
        assertEquals(0, ReporteService.minutosTarde(turno, a));   // dentro de la tolerancia
        a.setHoraEntrada(LocalTime.of(7, 12));
        assertEquals(12, ReporteService.minutosTarde(turno, a));  // pasada la tolerancia cuentan todos los minutos
        a.setSede(null);
        a.setHoraEntrada(LocalTime.of(7, 1));
        assertEquals(1, ReporteService.minutosTarde(turno, a));   // sin sede no hay tolerancia
    }
}
