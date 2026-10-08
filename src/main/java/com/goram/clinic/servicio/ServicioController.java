package com.goram.clinic.servicio;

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
@RequestMapping("/api/v1/servicios")
@RequiredArgsConstructor
public class ServicioController {

    private final ServicioService servicioService;

    @GetMapping
    public List<ServicioResponse> listar() {
        return servicioService.listar();
    }

    @PostMapping
    public ResponseEntity<ServicioResponse> crear(@Valid @RequestBody ServicioRequest request,
                                                  @AuthenticationPrincipal JwtPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicioService.crear(request, principal.rol()));
    }

    @PutMapping("/{id}")
    public ServicioResponse actualizar(@PathVariable UUID id, @Valid @RequestBody ServicioRequest request,
                                       @AuthenticationPrincipal JwtPrincipal principal) {
        return servicioService.actualizar(id, request, principal.rol());
    }

    @PatchMapping("/{id}/activo")
    public ServicioResponse cambiarActivo(@PathVariable UUID id, @Valid @RequestBody CambiarActivoRequest request,
                                          @AuthenticationPrincipal JwtPrincipal principal) {
        return servicioService.cambiarActivo(id, request.activo(), principal.rol());
    }
}
