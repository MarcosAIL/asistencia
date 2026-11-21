package com.asistencia.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

// Reloj del sistema (America/Lima, fijada en BackendApplication). Los servicios lo reciben inyectado
// para que las pruebas puedan "congelar" la hora.
@Configuration
public class RelojConfig {

    @Bean
    public Clock reloj() {
        return Clock.systemDefaultZone();
    }
}
