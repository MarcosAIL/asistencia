package com.asistencia.backend.payload.response;

import lombok.Data;

import java.util.List;

@Data
public class JwtResponse {
    private String token;
    private String type = "Bearer";
    private Long id;
    private String username;
    private List<String> roles;
    private List<String> urls;

    public JwtResponse(String accessToken, Long id, String username, List<String> roles, List<String> urls) {
        this.token = accessToken;
        this.id = id;
        this.username = username;
        this.roles = roles;
        this.urls = urls;
    }
}
