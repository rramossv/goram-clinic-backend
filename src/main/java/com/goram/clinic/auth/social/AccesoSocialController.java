package com.goram.clinic.auth.social;

import com.goram.clinic.auth.AuthService;
import com.goram.clinic.auth.LoginResponse;
import com.goram.clinic.auth.social.IdentidadSocialService.Proveedor;
import com.goram.clinic.tenancy.TenantContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AccesoSocialController {

    private final IdentidadSocialService identidades;
    private final AuthService authService;

    /** Que botones mostrar: client id publico de cada proveedor, o null si esta apagado. */
    public record AccesoSocialConfig(String google, String apple) {}

    @GetMapping("/api/v1/publico/acceso-social")
    public AccesoSocialConfig config() {
        return new AccesoSocialConfig(identidades.clientId(Proveedor.GOOGLE), identidades.clientId(Proveedor.APPLE));
    }

    public record AccesoSocialRequest(@NotNull Proveedor proveedor, @NotBlank String idToken, @Size(max = 255) String nombre) {}

    /** Con cuenta: sesion iniciada. Sin cuenta: el correo y nombre verificados para registrarse. */
    public record AccesoSocialResponse(LoginResponse sesion, String email, String nombre) {}

    @PostMapping("/api/v1/auth/social")
    public AccesoSocialResponse entrar(@Valid @RequestBody AccesoSocialRequest request) {
        IdentidadSocialService.Identidad id = identidades.verificar(request.proveedor(), request.idToken(), request.nombre());
        // igual que el login: buscar por correo cruza clinicas
        TenantContext.set(null, true);
        try {
            return new AccesoSocialResponse(authService.loginVerificado(id.email()).orElse(null), id.email(), id.nombre());
        } finally {
            TenantContext.clear();
        }
    }
}
