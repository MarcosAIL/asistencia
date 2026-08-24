package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Incidencia;
import com.asistencia.backend.repository.IncidenciaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/incidencias")
public class IncidenciaController {

    @Autowired
    private IncidenciaRepository incidenciaRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Incidencia> getAllIncidencias() {
        // En una app real podríamos paginar u ordenar por fecha reciente
        return incidenciaRepository.findAll();
    }
}
