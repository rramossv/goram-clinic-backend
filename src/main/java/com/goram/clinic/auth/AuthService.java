package com.goram.clinic.auth;

import com.goram.clinic.common.UnauthorizedException;
import com.goram.clinic.security.AuthUsuario;
import com.goram.clinic.security.JwtService;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;

    // El bypass de RLS para este bootstrap (buscar por email sin saber
    // todavia a que tenant pertenece) se activa en el controlador.
    public LoginResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Credenciales invalidas");
        }

        Usuario usuario = usuarioRepository.findByEmail(request.email())
                .orElseThrow(() -> new UnauthorizedException("Credenciales invalidas"));

        AuthUsuario authUsuario = new AuthUsuario(usuario);
        String token = jwtService.generarToken(authUsuario);

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationMinutes(),
                usuario.getId(),
                usuario.getTenant() != null ? usuario.getTenant().getId() : null,
                usuario.getRol().name(),
                usuario.getEmail(),
                usuario.getNombre());
    }
}
