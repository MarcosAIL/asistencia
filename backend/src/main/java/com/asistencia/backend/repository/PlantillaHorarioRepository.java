package com.asistencia.backend.repository;

import com.asistencia.backend.models.PlantillaHorario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PlantillaHorarioRepository extends JpaRepository<PlantillaHorario, Long> {
    List<PlantillaHorario> findByActivaTrue();
}
