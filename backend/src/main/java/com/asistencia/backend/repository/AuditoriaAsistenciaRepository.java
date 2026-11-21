package com.asistencia.backend.repository;

import com.asistencia.backend.models.AuditoriaAsistencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditoriaAsistenciaRepository extends JpaRepository<AuditoriaAsistencia, Long> {
    List<AuditoriaAsistencia> findTop500ByOrderByFechaModificacionDesc();
    List<AuditoriaAsistencia> findByAsistenciaIdOrderByFechaModificacionDesc(Long asistenciaId);
}
