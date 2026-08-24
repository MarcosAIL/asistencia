package com.asistencia.backend.repository;

import com.asistencia.backend.models.Asistencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.asistencia.backend.models.Usuario;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AsistenciaRepository extends JpaRepository<Asistencia, Long> {
    Optional<Asistencia> findByUsuarioAndFecha(Usuario usuario, LocalDate fecha);
    List<Asistencia> findByUsuarioAndFechaBetween(Usuario usuario, LocalDate startDate, LocalDate endDate);
}
