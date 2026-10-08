package com.goram.clinic.usuario;

import com.goram.clinic.common.CambiarActivoRequest;
import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;

    // Sin WHERE tenant_id aqui a proposito: el aislamiento lo aplica la
    // politica RLS de la migracion V2, no el codigo de la aplicacion.
    @GetMapping
    public List<UsuarioResumen> listar() {
        return usuarioService.listar();
    }

    @PostMapping
    public ResponseEntity<UsuarioResumen> crear(@Valid @RequestBody CrearUsuarioRequest request,
                                                 @AuthenticationPrincipal JwtPrincipal principal) {
        UsuarioResumen creado = usuarioService.crear(request, principal.rol());
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @PatchMapping("/{id}/activo")
    public UsuarioResumen cambiarActivo(@PathVariable UUID id,
                                         @Valid @RequestBody CambiarActivoRequest request,
                                         @AuthenticationPrincipal JwtPrincipal principal) {
        return usuarioService.cambiarActivo(id, request.activo(), principal.rol(), principal.usuarioId());
    }

    @PutMapping("/{id}")
    public UsuarioResumen actualizar(@PathVariable UUID id, @Valid @RequestBody ActualizarUsuarioRequest request,
                                     @AuthenticationPrincipal JwtPrincipal principal) {
        return usuarioService.actualizar(id, request, principal.rol(), principal.usuarioId());
    }

    @PatchMapping("/me")
    public UsuarioResumen actualizarMiNombre(@Valid @RequestBody ActualizarMiNombreRequest request,
                                             @AuthenticationPrincipal JwtPrincipal principal) {
        return usuarioService.actualizarMiNombre(principal.usuarioId(), request.nombre());
    }

    @PatchMapping("/me/password")
    public ResponseEntity<Void> cambiarMiPassword(@Valid @RequestBody CambiarPasswordRequest request,
                                                   @AuthenticationPrincipal JwtPrincipal principal) {
        usuarioService.cambiarMiPassword(principal.usuarioId(), request.passwordActual(), request.passwordNueva());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/password")
    public ResponseEntity<Void> restablecerPassword(@PathVariable UUID id,
                                                      @Valid @RequestBody RestablecerPasswordRequest request,
                                                      @AuthenticationPrincipal JwtPrincipal principal) {
        usuarioService.restablecerPassword(id, request.passwordNueva(), principal.rol(), principal.usuarioId());
        return ResponseEntity.noContent().build();
    }
}
