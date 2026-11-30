package com.goram.clinic.auth;

import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.tenancy.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        // Bootstrap: buscar el usuario por email cruza tenants (todavia no se
        // sabe a cual pertenece). Se fija aqui, antes de entrar al proxy
        // @Transactional del repositorio, para que aplique al checkout de
        // conexion correcto.
        TenantContext.set(null, true);
        try {
            return authService.login(request);
        } finally {
            TenantContext.clear();
        }
    }

    @PostMapping("/renovar")
    public LoginResponse renovar(@AuthenticationPrincipal JwtPrincipal principal) {
        // el super admin no tiene tenant: igual que en login se busca sin RLS
        TenantContext.set(null, true);
        try {
            return authService.renovar(principal.usuarioId());
        } finally {
            TenantContext.clear();
        }
    }

    // endpoint protegido de prueba: confirma que el JWT + resolucion de tenant
    // funcionan de extremo a extremo (sin volver a consultar la base de datos)
    @GetMapping("/me")
    public JwtPrincipal me(@AuthenticationPrincipal JwtPrincipal principal) {
        return principal;
    }

    @PostMapping("/olvide-password")
    public ResponseEntity<Void> olvidePassword(@Valid @RequestBody OlvidePasswordRequest request) {
        TenantContext.set(null, true);
        try {
            passwordResetService.solicitar(request.email());
        } finally {
            TenantContext.clear();
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/restablecer-password")
    public ResponseEntity<Void> restablecerPassword(@Valid @RequestBody RestablecerPasswordConTokenRequest request) {
        TenantContext.set(null, true);
        try {
            passwordResetService.restablecer(request.token(), request.passwordNueva());
        } finally {
            TenantContext.clear();
        }
        return ResponseEntity.noContent().build();
    }
}
