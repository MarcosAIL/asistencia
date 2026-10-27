package com.asistencia.backend.config;

import com.asistencia.backend.models.Rol;
import com.asistencia.backend.models.Usuario;
import com.asistencia.backend.repository.RolRepository;
import com.asistencia.backend.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

// @Component // Comentado para evitar conflicto con el DataSeeder existente
public class DataSeeder implements CommandLineRunner {

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) throws Exception {
        // Lógica desactivada por conflicto
    }

    private void crearRolSiNoExiste(String nombreRol) {
        // Lógica desactivada
    }
}
