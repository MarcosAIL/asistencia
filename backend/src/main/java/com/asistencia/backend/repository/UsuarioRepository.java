package com.asistencia.backend.repository;

import com.asistencia.backend.models.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByUsername(String username);
    Boolean existsByUsername(String username);
    Boolean existsByDni(String dni);

    List<Usuario> findByEliminadoFalse();
    Optional<Usuario> findByUsernameAndEliminadoFalse(String username);
}
