package com.asistencia.backend.repository;

import com.asistencia.backend.models.AsignacionTurno;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.asistencia.backend.models.Usuario;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AsignacionTurnoRepository extends JpaRepository<AsignacionTurno, Long> {
    List<AsignacionTurno> findByUsuario(Usuario usuario);
    // Un trabajador tiene como máximo un turno por día. Se usa findFirst para que un duplicado
    // heredado de versiones anteriores no provoque un error 500 en la marcación.
    Optional<AsignacionTurno> findFirstByUsuarioAndFechaOrderByIdAsc(Usuario usuario, LocalDate fecha);

    default Optional<AsignacionTurno> findByUsuarioAndFecha(Usuario usuario, LocalDate fecha) {
        return findFirstByUsuarioAndFechaOrderByIdAsc(usuario, fecha);
    }

    boolean existsByUsuarioAndFecha(Usuario usuario, LocalDate fecha);
    boolean existsByUsuarioAndFechaAndIdNot(Usuario usuario, LocalDate fecha, Long id);
    List<AsignacionTurno> findByFecha(LocalDate fecha);
    List<AsignacionTurno> findByUsuarioAndFechaBetween(Usuario usuario, LocalDate start, LocalDate end);
}
