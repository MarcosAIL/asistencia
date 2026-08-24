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
    Optional<AsignacionTurno> findByUsuarioAndFecha(Usuario usuario, LocalDate fecha);
    List<AsignacionTurno> findByFecha(LocalDate fecha);
    List<AsignacionTurno> findByUsuarioAndFechaBetween(Usuario usuario, LocalDate start, LocalDate end);
}
