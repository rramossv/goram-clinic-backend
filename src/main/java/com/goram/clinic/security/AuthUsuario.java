package com.goram.clinic.security;

import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

// Puente entre la tabla usuarios y Spring Security. Usado solo durante el login
// (para validar credenciales); una vez emitido el JWT, las peticiones siguientes
// no vuelven a tocar la base de datos (ver JwtAuthenticationFilter/JwtPrincipal).
@Getter
public class AuthUsuario implements UserDetails {

    private final UUID usuarioId;
    private final UUID tenantId;
    private final String email;
    private final String passwordHash;
    private final Rol rol;
    private final boolean activo;

    public AuthUsuario(Usuario usuario) {
        this.usuarioId = usuario.getId();
        this.tenantId = usuario.getTenant() != null ? usuario.getTenant().getId() : null;
        this.email = usuario.getEmail();
        this.passwordHash = usuario.getPasswordHash();
        this.rol = usuario.getRol();
        this.activo = usuario.isActivo();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + rol.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return activo;
    }
}
