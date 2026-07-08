package com.asistencia.backend.repository;

import com.asistencia.backend.models.Area;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AreaRepository extends JpaRepository<Area, Long> {
    List<Area> findBySedeId(Long sedeId);
}
