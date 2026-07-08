package com.asistencia.backend.repository;

import com.asistencia.backend.models.Privilegio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PrivilegioRepository extends JpaRepository<Privilegio, Integer> {
    Optional<Privilegio> findByNombre(String nombre);
}
