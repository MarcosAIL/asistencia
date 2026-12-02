package com.asistencia.backend.controllers;

import com.asistencia.backend.models.AuditoriaAcceso;
import com.asistencia.backend.payload.request.CambioPasswordRequest;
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

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    JwtUtils jwtUtils;

    @Autowired
    AuditoriaAccesoRepository auditoriaAccesoRepository;

    @Autowired
    com.asistencia.backend.services.BloqueoLoginService bloqueoLoginService;

    @Autowired
    com.asistencia.backend.services.CambioPasswordService cambioPasswordService;

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        } else {
            // El proxy (Apache/Nginx) agrega la IP real al final: lo que venga antes lo pudo escribir el cliente
            String[] partes = ip.split(",");
            ip = partes[partes.length - 1].trim();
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

        // Este equipo quedó bloqueado para esta cuenta por intentos fallidos: ni siquiera se verifica la contraseña
        java.util.Optional<Long> bloqueo = bloqueoLoginService.minutosRestantes(loginRequest.getUsername(), ip);
        if (bloqueo.isPresent()) {
            auditoriaAccesoRepository.save(new AuditoriaAcceso(
                    loginRequest.getUsername(), ip, LocalDateTime.now(), false, "Intento desde un equipo bloqueado", userAgent));
            return ResponseEntity.status(423).body(new MessageResponse(
                    "Demasiados intentos fallidos desde este equipo. Intente de nuevo en " + bloqueo.get()
                            + " minuto(s) o pida al administrador que la desbloquee."));
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));

            SecurityContextHolder.getContext().setAuthentication(authentication);
            String jwt = jwtUtils.generateJwtToken(authentication, Boolean.TRUE.equals(loginRequest.getRecordar()));

            UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
            List<String> roles = userDetails.getAuthorities().stream()
                    .map(item -> item.getAuthority())
                    .collect(Collectors.toList());

            bloqueoLoginService.registrarExito(loginRequest.getUsername(), ip);

            // RF19: Auditoría de acceso exitoso
            auditoriaAccesoRepository.save(new AuditoriaAcceso(
                    loginRequest.getUsername(), ip, LocalDateTime.now(), true, "Autenticación exitosa", userAgent));

            return ResponseEntity.ok(new JwtResponse(jwt,
                    userDetails.getId(),
                    userDetails.getUsername(),
                    roles,
                    userDetails.getUrlsPermitidas(),
                    cambioPasswordService.debeCambiarAlIngresar(userDetails.getUsername(), loginRequest.getPassword())));
        } catch (AuthenticationException e) {
            // RF19: Auditoría de fallo de autenticación
            boolean bloqueada = bloqueoLoginService.registrarFallo(loginRequest.getUsername(), ip);
            auditoriaAccesoRepository.save(new AuditoriaAcceso(
                    loginRequest.getUsername(), ip, LocalDateTime.now(), false,
                    bloqueada ? "Fallo de credenciales: equipo bloqueado temporalmente para esta cuenta" : "Fallo de credenciales o usuario inválido",
                    userAgent));
            if (bloqueada) {
                return ResponseEntity.status(423).body(new MessageResponse(
                        "Demasiados intentos fallidos. Desde este equipo no podrá intentar de nuevo durante "
                                + bloqueoLoginService.getMinutosBloqueo() + " minutos."));
            }
            return ResponseEntity.status(401).body(new MessageResponse("Error: Credenciales incorrectas o usuario no autorizado."));
        }
    }

    // Cambio de contraseña del propio usuario (obligatorio en el primer ingreso)
    @PostMapping("/cambiar-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> cambiarPassword(@Valid @RequestBody CambioPasswordRequest cambio, Authentication authentication,
                                             HttpServletRequest request) {
        UserDetailsImpl usuario = (UserDetailsImpl) authentication.getPrincipal();
        try {
            cambioPasswordService.cambiar(usuario.getId(), cambio.getPasswordActual(), cambio.getPasswordNueva());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new MessageResponse(e.getMessage()));
        }
        // El cambio cierra todas las sesiones abiertas (otros celulares o PCs). Este equipo recibe un token
        // nuevo, con la misma duración que tenía, para seguir trabajando sin volver a ingresar.
        String tokenActual = request.getHeader("Authorization").substring(7);
        String tokenNuevo = jwtUtils.generarToken(usuario.getUsername(), jwtUtils.esSesionRecordada(tokenActual));
        return ResponseEntity.ok(java.util.Map.of("message", "Contraseña actualizada correctamente.", "token", tokenNuevo));
    }

    // RF19: Endpoint para consulta de auditoría de accesos
    @GetMapping("/auditoria-accesos")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<List<AuditoriaAcceso>> getAuditoriaAccesos() {
        return ResponseEntity.ok(auditoriaAccesoRepository.findTop500ByOrderByFechaHoraDesc());
    }
}
