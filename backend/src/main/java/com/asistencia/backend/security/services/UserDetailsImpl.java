package com.asistencia.backend.security.services;

import com.asistencia.backend.models.Usuario;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

public class UserDetailsImpl implements UserDetails {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String username;

    @JsonIgnore
    private String password;

    private Collection<? extends GrantedAuthority> authorities;
    private Boolean activo;
    private List<String> urlsPermitidas;
    private boolean debeCambiarPassword;
    private java.time.LocalDateTime passwordCambiadoEn;

    public UserDetailsImpl(Long id, String username, String password, Boolean activo,
                           Collection<? extends GrantedAuthority> authorities, List<String> urlsPermitidas,
                           boolean debeCambiarPassword) {
        this.debeCambiarPassword = debeCambiarPassword;
        this.id = id;
        this.username = username;
        this.password = password;
        this.activo = activo;
        this.authorities = authorities;
        this.urlsPermitidas = urlsPermitidas;
    }

    public static UserDetailsImpl build(Usuario usuario) {
        List<GrantedAuthority> authorities = usuario.getRoles().stream()
                .map(rol -> new SimpleGrantedAuthority(rol.getNombre()))
                .collect(Collectors.toList());

        List<String> urlsPermitidas = usuario.getRoles().stream()
                .flatMap(rol -> rol.getPrivilegios().stream())
                .map(privilegio -> privilegio.getUrl())
                .filter(url -> url != null && !url.isEmpty())
                .distinct()
                .collect(Collectors.toList());

        UserDetailsImpl detalle = new UserDetailsImpl(
                usuario.getId(),
                usuario.getUsername(),
                usuario.getPassword(),
                usuario.getActivo(),
                authorities,
                urlsPermitidas,
                Boolean.TRUE.equals(usuario.getDebeCambiarPassword()));
        detalle.passwordCambiadoEn = usuario.getPasswordCambiadoEn();
        return detalle;
    }

    public java.time.LocalDateTime getPasswordCambiadoEn() {
        return passwordCambiadoEn;
    }

    public boolean isDebeCambiarPassword() {
        return debeCambiarPassword;
    }

    public List<String> getUrlsPermitidas() {
        return urlsPermitidas;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    public Long getId() {
        return id;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return Boolean.TRUE.equals(activo);
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return Boolean.TRUE.equals(activo);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UserDetailsImpl user = (UserDetailsImpl) o;
        return id.equals(user.id);
    }
}
