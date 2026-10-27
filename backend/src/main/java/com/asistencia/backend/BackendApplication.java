package com.asistencia.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
public class BackendApplication {

	public static void main(String[] args) {
		// Las horas de marcación, tardanzas y alertas se calculan con LocalDateTime.now():
		// se fija la hora de Perú para que el VPS (normalmente en UTC) no las desplace 5 horas
		TimeZone.setDefault(TimeZone.getTimeZone("America/Lima"));
		SpringApplication.run(BackendApplication.class, args);
	}

}
