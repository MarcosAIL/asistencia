package com.asistencia.backend.repository;

import com.asistencia.backend.models.AuditoriaAsistencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditoriaAsistenciaRepository extends JpaRepository<AuditoriaAsistencia, Long> {
}
