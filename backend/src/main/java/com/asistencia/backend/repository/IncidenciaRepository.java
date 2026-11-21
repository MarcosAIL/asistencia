package com.asistencia.backend.repository;

import com.asistencia.backend.models.Incidencia;
import com.asistencia.backend.models.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface IncidenciaRepository extends JpaRepository<Incidencia, Long> {
    List<Incidencia> findTop500ByOrderByFechaReporteDesc();

    List<Incidencia> findTop5ByResueltaFalseOrderByFechaReporteDesc();
    List<Incidencia> findByResueltaFalseOrderByFechaReporteDesc();
    long countByResueltaFalse();
    boolean existsByUsuarioAndTipoAndFechaReporteBetween(Usuario usuario, String tipo, LocalDateTime desde, LocalDateTime hasta);
}
