package com.asistencia.backend.repository;

import com.asistencia.backend.models.ObservacionTareo;
import com.asistencia.backend.models.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ObservacionTareoRepository extends JpaRepository<ObservacionTareo, Long> {
    Optional<ObservacionTareo> findByUsuarioAndAnioAndMes(Usuario usuario, Integer anio, Integer mes);

    List<ObservacionTareo> findByAnioAndMes(Integer anio, Integer mes);
}
