package com.asistencia.backend.repository;

import com.asistencia.backend.models.Incidencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IncidenciaRepository extends JpaRepository<Incidencia, Long> {
    List<Incidencia> findAllByOrderByFechaReporteDesc();
    List<Incidencia> findByResueltaFalseOrderByFechaReporteDesc();
    long countByResueltaFalse();
}
