package com.asistencia.backend.repository;

import com.asistencia.backend.models.AsignacionTurno;
import com.asistencia.backend.models.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface AsignacionTurnoRepository extends JpaRepository<AsignacionTurno, Long> {
    List<AsignacionTurno> findByUsuario(Usuario usuario);

    // Normalmente un turno por día; en casos excepcionales puede haber más (ordenados por hora de inicio)
    List<AsignacionTurno> findByUsuarioAndFechaOrderByTurnoHoraInicioAsc(Usuario usuario, LocalDate fecha);

    boolean existsByUsuarioAndFecha(Usuario usuario, LocalDate fecha);

    List<AsignacionTurno> findByFecha(LocalDate fecha);

    List<AsignacionTurno> findByUsuarioAndFechaBetween(Usuario usuario, LocalDate start, LocalDate end);

    // Todas las asignaciones de un periodo en una sola consulta (tareo)
    List<AsignacionTurno> findByFechaBetween(LocalDate desde, LocalDate hasta);

    // Solo las asignaciones del personal volante (la base de datos filtra, no Java)
    @Query("SELECT DISTINCT a FROM AsignacionTurno a JOIN a.usuario u JOIN u.roles r WHERE UPPER(r.nombre) = 'ROLE_VOLANTE'")
    List<AsignacionTurno> findDeVolantes();
}
