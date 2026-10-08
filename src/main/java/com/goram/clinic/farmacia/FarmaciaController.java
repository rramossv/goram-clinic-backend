package com.goram.clinic.farmacia;

import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/farmacias")
@RequiredArgsConstructor
public class FarmaciaController {

    private final FarmaciaService farmaciaService;

    @GetMapping
    public List<FarmaciaResponse> listar() {
        return farmaciaService.listar();
    }

    @PostMapping
    public ResponseEntity<FarmaciaResponse> crear(@Valid @RequestBody FarmaciaRequest request,
                                                  @AuthenticationPrincipal JwtPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(farmaciaService.crear(request, principal.rol()));
    }

    @PutMapping("/{id}")
    public FarmaciaResponse actualizar(@PathVariable UUID id, @Valid @RequestBody FarmaciaRequest request,
                                       @AuthenticationPrincipal JwtPrincipal principal) {
        return farmaciaService.actualizar(id, request, principal.rol());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable UUID id, @AuthenticationPrincipal JwtPrincipal principal) {
        farmaciaService.eliminar(id, principal.rol());
        return ResponseEntity.noContent().build();
    }
}
