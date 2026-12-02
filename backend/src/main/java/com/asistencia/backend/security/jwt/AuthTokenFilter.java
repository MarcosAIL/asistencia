package com.asistencia.backend.security.jwt;

import com.asistencia.backend.security.services.UserDetailsImpl;
import com.asistencia.backend.security.services.UserDetailsServiceImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class AuthTokenFilter extends OncePerRequestFilter {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AuthTokenFilter.class);

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private UserDetailsServiceImpl userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String jwt = parseJwt(request);
            if (jwt != null && jwtUtils.validateJwtToken(jwt)) {
                String username = jwtUtils.getUserNameFromJwtToken(jwt);

                UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                // Un usuario desactivado, o cuya contraseña cambió después de emitirse el token, pierde el acceso
                // de inmediato aunque el token aún no haya expirado
                if (!userDetails.isEnabled() || tokenAnteriorAlCambioDePassword(userDetails, jwt)) {
                    filterChain.doFilter(request, response);
                    return;
                }
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                userDetails,
                                null,
                                userDetails.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                // Con la contraseña inicial (DNI o la que puso el admin) solo puede cambiarla:
                // así quien conoce el DNI de un compañero no puede marcar por él sin que se note
                if (userDetails instanceof UserDetailsImpl detalle && detalle.isDebeCambiarPassword()
                        && !request.getServletPath().startsWith("/api/auth/")) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"message\":\"Debe cambiar su contraseña antes de continuar.\",\"codigo\":\"CAMBIO_PASSWORD\"}");
                    return;
                }

                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        } catch (Exception e) {
            log.warn("No se pudo autenticar la petición: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    // El token guarda la hora en segundos: se compara con el cambio de contraseña truncado a segundos,
    // así el token nuevo que se entrega al cambiarla (emitido en ese mismo segundo) sigue valiendo
    private boolean tokenAnteriorAlCambioDePassword(UserDetails userDetails, String jwt) {
        if (!(userDetails instanceof UserDetailsImpl detalle) || detalle.getPasswordCambiadoEn() == null) return false;
        java.time.Instant cambio = detalle.getPasswordCambiadoEn().atZone(java.time.ZoneId.systemDefault())
                .toInstant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        return jwtUtils.emitidoEn(jwt).isBefore(cambio);
    }

    private String parseJwt(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");

        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            return headerAuth.substring(7);
        }

        return null;
    }
}
