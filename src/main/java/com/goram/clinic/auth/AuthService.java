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

import java.util.UUID;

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
        String email = correoGuardado(request.email());
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password()));
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Credenciales inválidas");
        }

        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Credenciales inválidas"));
        return emitir(usuario);
    }

    /**
     * El correo tal como esta guardado. Si se escribio exacto, no cambia nada; si
     * no, se busca sin distinguir mayusculas (el celular pone "Ana@..." solo).
     */
    private String correoGuardado(String email) {
        if (email == null) {
            return null;
        }
        String limpio = email.trim();
        if (usuarioRepository.existsByEmail(limpio)) {
            return limpio;
        }
        try {
            return usuarioRepository.findByEmailIgnoreCase(limpio).map(Usuario::getEmail).orElse(limpio);
        } catch (org.springframework.dao.IncorrectResultSizeDataAccessException e) {
            // dos cuentas que solo difieren en mayusculas: exige el correo exacto
            return limpio;
        }
    }

    /**
     * Entrar con Google o Apple: el correo ya viene verificado por el proveedor
     * (IdentidadSocialService). Vacio si no hay cuenta con ese correo.
     */
    @Transactional(readOnly = true)
    public java.util.Optional<LoginResponse> loginVerificado(String email) {
        java.util.Optional<Usuario> usuario = usuarioRepository.findByEmailIgnoreCase(email);
        if (usuario.isPresent() && !usuario.get().isActivo()) {
            throw new UnauthorizedException("Su usuario está desactivado. Pida acceso al administrador de su clínica.");
        }
        return usuario.map(this::emitir);
    }

    /**
     * Sesion deslizante: mientras el sistema esta abierto, el navegador pide un
     * token nuevo antes de que venza el actual. Se vuelve a leer el usuario, asi
     * que un usuario desactivado o una clinica suspendida no se renuevan.
     */
    @Transactional(readOnly = true)
    public LoginResponse renovar(UUID usuarioId) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .filter(Usuario::isActivo)
                .orElseThrow(() -> new UnauthorizedException("Su sesión ya no es válida"));
        return emitir(usuario);
    }

    private LoginResponse emitir(Usuario usuario) {
        // Suspension manual de GoRam (no la falta de pago: esa deja entrar para
        // pagar y la bloquea AccesoSuscripcion). No revoca JWTs ya emitidos.
        if (usuario.getTenant() != null && usuario.getTenant().getEstado() == EstadoTenant.SUSPENDIDO) {
            throw new UnauthorizedException("Esta clínica está suspendida. Escríbanos a soporte@goramsv.com");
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
                usuario.getTenant() != null ? usuario.getTenant().getNombre() : null,
                usuario.getTenant() != null ? usuario.getTenant().getPais().name() : null,
                usuario.getTenant() != null ? usuario.getTenant().getZonaHoraria() : null);
    }
}
