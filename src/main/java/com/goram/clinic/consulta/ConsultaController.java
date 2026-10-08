package com.goram.clinic.consulta;

import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/consultas")
@RequiredArgsConstructor
public class ConsultaController {

    private final ConsultaService consultaService;

    @PostMapping
    public ResponseEntity<ConsultaResponse> crear(@Valid @RequestBody ConsultaRequest request,
                                                  @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return ResponseEntity.status(HttpStatus.CREATED).body(consultaService.crear(request));
    }

    @PutMapping("/{id}")
    public ConsultaResponse actualizar(@PathVariable UUID id, @Valid @RequestBody ConsultaRequest request,
                                       @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return consultaService.actualizar(id, request);
    }

    @GetMapping("/{id}")
    public ConsultaResponse obtener(@PathVariable UUID id, @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return consultaService.obtener(id);
    }

    @GetMapping("/por-cita/{citaId}")
    public ConsultaResponse obtenerPorCita(@PathVariable UUID citaId, @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return consultaService.obtenerPorCita(citaId);
    }
}
