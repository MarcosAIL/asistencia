package com.asistencia.backend.security.jwt;

import com.asistencia.backend.security.services.UserDetailsImpl;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.time.Instant;
import java.util.Date;

@Component
public class JwtUtils {

    private static final Logger log = LoggerFactory.getLogger(JwtUtils.class);
    // Marca los tokens de sesión recordada (APK) para renovarlos con la misma duración
    private static final String CLAIM_RECORDAR = "rec";

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expirationMs}")
    private long jwtExpirationMs;

    // Sesión recordada en el APK: el celular es personal y no debe pedir credenciales cada día
    @Value("${jwt.expiracion-recordar-dias:30}")
    private long diasSesionRecordada;

    private Key key() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes());
    }

    public String generateJwtToken(Authentication authentication, boolean recordar) {
        UserDetailsImpl userPrincipal = (UserDetailsImpl) authentication.getPrincipal();
        return generarToken(userPrincipal.getUsername(), recordar);
    }

    public String generarToken(String username, boolean recordar) {
        long duracionMs = recordar ? diasSesionRecordada * 24L * 60 * 60 * 1000 : jwtExpirationMs;
        Date ahora = new Date();
        return Jwts.builder()
                .setSubject(username)
                .setIssuedAt(ahora)
                .setExpiration(new Date(ahora.getTime() + duracionMs))
                .claim(CLAIM_RECORDAR, recordar)
                .signWith(key(), SignatureAlgorithm.HS256)
                .compact();
    }

    private Claims claims(String token) {
        return Jwts.parserBuilder().setSigningKey(key()).build().parseClaimsJws(token).getBody();
    }

    public String getUserNameFromJwtToken(String token) {
        return claims(token).getSubject();
    }

    /** Momento en que se emitió el token (precisión de segundos). */
    public Instant emitidoEn(String token) {
        Date iat = claims(token).getIssuedAt();
        return iat != null ? iat.toInstant() : Instant.EPOCH;
    }

    public boolean esSesionRecordada(String token) {
        return Boolean.TRUE.equals(claims(token).get(CLAIM_RECORDAR, Boolean.class));
    }

    public boolean validateJwtToken(String authToken) {
        try {
            claims(authToken);
            return true;
        } catch (ExpiredJwtException e) {
            log.debug("Token JWT vencido: {}", e.getMessage());
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Token JWT inválido: {}", e.getMessage());
        }
        return false;
    }
}
