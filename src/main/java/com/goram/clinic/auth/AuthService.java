package com.goram.clinic.auth;

import com.goram.clinic.common.UnauthorizedException;
import com.goram.clinic.security.AuthUsuario;
import com.goram.clinic.security.JwtService;
import com.goram.clinic.tenant.EstadoTenant;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;

    // El bypass de RLS para este bootstrap (buscar por email sin saber
    // todavia a que tenant pertenece) se activa en el controlador. @Transactional
    // aqui es necesario para poder leer usuario.getTenant() (proxy lazy) mas
    // abajo sin LazyInitializationException.
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Credenciales inválidas");
        }

        Usuario usuario = usuarioRepository.findByEmail(request.email())
                .orElseThrow(() -> new UnauthorizedException("Credenciales inválidas"));

        // Bloquea sesiones NUEVAS de una clinica suspendida por falta de pago
        // (ver SuscripcionRenovacionJob). No revoca JWTs ya emitidos -- esos
        // siguen validos hasta que expiran (maximo jwt.expiration-minutes).
        if (usuario.getTenant() != null && usuario.getTenant().getEstado() == EstadoTenant.SUSPENDIDO) {
            throw new UnauthorizedException("La clínica está suspendida por falta de pago");
        }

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
                usuario.getNombre(),
                usuario.isAtiendePacientes(),
                usuario.getTenant() != null ? usuario.getTenant().getTipoPractica().name() : null,
                usuario.getTenant() != null ? usuario.getTenant().getNombre() : null);
    }
}
