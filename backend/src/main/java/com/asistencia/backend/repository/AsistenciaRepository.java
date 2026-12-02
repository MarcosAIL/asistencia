package com.asistencia.backend.repository;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Asistencia;
import com.asistencia.backend.models.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AsistenciaRepository extends JpaRepository<Asistencia, Long> {

    Optional<Asistencia> findFirstByAsignacionOrderByIdAsc(AsignacionTurno asignacion);

    List<Asistencia> findByAsignacion(AsignacionTurno asignacion);

    // Registro de día completo (vacaciones, licencias, asistencias anteriores a los turnos múltiples)
    Optional<Asistencia> findFirstByUsuarioAndFechaAndAsignacionIsNullOrderByIdAsc(Usuario usuario, LocalDate fecha);

    List<Asistencia> findByUsuarioAndFechaOrderByIdAsc(Usuario usuario, LocalDate fecha);

    /**
     * Asistencia de un turno concreto. Si no hay una ligada al turno, se usa el registro de día completo
     * (así una ausencia justificada cubre todos los turnos de ese día).
     */
    default Optional<Asistencia> asistenciaDeTurno(AsignacionTurno asignacion) {
        return findFirstByAsignacionOrderByIdAsc(asignacion)
                .or(() -> findFirstByUsuarioAndFechaAndAsignacionIsNullOrderByIdAsc(asignacion.getUsuario(), asignacion.getFecha()));
    }

    List<Asistencia> findByUsuarioAndFechaBetween(Usuario usuario, LocalDate startDate, LocalDate endDate);

    // Todas las asistencias de un periodo en una sola consulta (tareo y reportes)
    List<Asistencia> findByFechaBetween(LocalDate desde, LocalDate hasta);

    List<Asistencia> findByFecha(LocalDate fecha);

    // Marcaciones recientes hechas desde un celular por otros trabajadores (regla: un celular, un trabajador)
    @Query("""
            SELECT a FROM Asistencia a
            WHERE a.fecha >= :desde AND a.usuario <> :usuario
              AND (a.dispositivoEntrada = :dispositivo OR a.dispositivoSalida = :dispositivo)
            """)
    List<Asistencia> marcadasConDispositivoPorOtros(@Param("dispositivo") String dispositivo,
                                                    @Param("usuario") Usuario usuario,
                                                    @Param("desde") LocalDate desde);

    // Listado paginado de la pantalla de Control Manual, con filtros resueltos en la base de datos
    @Query("""
            SELECT a FROM Asistencia a JOIN a.usuario u
            WHERE a.fecha BETWEEN :desde AND :hasta
              AND (:estado IS NULL OR a.estado = :estado)
              AND (:texto IS NULL OR LOWER(CONCAT(u.nombres, ' ', u.apellidos, ' ', u.dni)) LIKE :texto)
            ORDER BY a.fecha DESC, a.id DESC
            """)
    Page<Asistencia> buscar(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                            @Param("estado") String estado, @Param("texto") String texto, Pageable pagina);
}
