package com.asistencia.backend.controllers;

import com.asistencia.backend.models.AuditoriaAcceso;
import com.asistencia.backend.payload.request.LoginRequest;
import com.asistencia.backend.payload.response.JwtResponse;
import com.asistencia.backend.payload.response.MessageResponse;
import com.asistencia.backend.repository.AuditoriaAccesoRepository;
import com.asistencia.backend.security.jwt.JwtUtils;
import com.asistencia.backend.security.services.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    JwtUtils jwtUtils;

    @Autowired
    AuditoriaAccesoRepository auditoriaAccesoRepository;

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        } else {
            ip = ip.split(",")[0].trim();
        }
        return ip != null ? ip : "127.0.0.1";
    }

    @PostMapping("/login")
    public ResponseEntity<?> authenticateUser(@Valid @RequestBody LoginRequest loginRequest, HttpServletRequest request) {
        String ip = getClientIp(request);
        String userAgent = request.getHeader("User-Agent");
        if (userAgent != null && userAgent.length() > 250) {
            userAgent = userAgent.substring(0, 250);
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));

            SecurityContextHolder.getContext().setAuthentication(authentication);
            String jwt = jwtUtils.generateJwtToken(authentication);

            UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
            List<String> roles = userDetails.getAuthorities().stream()
                    .map(item -> item.getAuthority())
                    .collect(Collectors.toList());

            // RF19: Auditoría de acceso exitoso
            auditoriaAccesoRepository.save(new AuditoriaAcceso(
                    loginRequest.getUsername(), ip, LocalDateTime.now(), true, "Autenticación exitosa", userAgent));

            return ResponseEntity.ok(new JwtResponse(jwt,
                    userDetails.getId(),
                    userDetails.getUsername(),
                    roles,
                    userDetails.getUrlsPermitidas()));
        } catch (AuthenticationException e) {
            // RF19: Auditoría de fallo de autenticación
            auditoriaAccesoRepository.save(new AuditoriaAcceso(
                    loginRequest.getUsername(), ip, LocalDateTime.now(), false, "Fallo de credenciales o usuario inválido", userAgent));
            return ResponseEntity.status(401).body(new MessageResponse("Error: Credenciales incorrectas o usuario no autorizado."));
        }
    }

    // RF19: Endpoint para consulta de auditoría de accesos
    @GetMapping("/auditoria-accesos")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<AuditoriaAcceso>> getAuditoriaAccesos() {
        return ResponseEntity.ok(auditoriaAccesoRepository.findAllByOrderByFechaHoraDesc());
    }
}
