package com.goram.clinic.cita;

import com.goram.clinic.notificacion.RecordatorioCitaService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/citas")
@RequiredArgsConstructor
public class CitaController {

    private final CitaService citaService;
    private final RecordatorioCitaService recordatorioCitaService;

    @PostMapping
    public ResponseEntity<CitaResponse> crear(@Valid @RequestBody CitaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(citaService.crear(request));
    }

    @PostMapping("/sin-cita")
    public ResponseEntity<CitaResponse> crearSinCita(@Valid @RequestBody SinCitaRequest request,
                                                     @org.springframework.security.core.annotation.AuthenticationPrincipal com.goram.clinic.security.JwtPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(citaService.crearSinCita(request, principal != null ? principal.usuarioId() : null));
    }

    @GetMapping
    public List<CitaResponse> listar(@RequestParam(required = false) UUID doctorId) {
        return citaService.listar(doctorId);
    }

    @GetMapping("/{id}")
    public CitaResponse obtener(@PathVariable UUID id) {
        return citaService.obtener(id);
    }

    @PutMapping("/{id}")
    public CitaResponse actualizar(@PathVariable UUID id, @Valid @RequestBody CitaRequest request) {
        return citaService.actualizar(id, request);
    }

    @PatchMapping("/{id}/estado")
    public CitaResponse cambiarEstado(@PathVariable UUID id, @Valid @RequestBody CambiarEstadoRequest request,
                                      @org.springframework.security.core.annotation.AuthenticationPrincipal com.goram.clinic.security.JwtPrincipal principal) {
        return citaService.cambiarEstado(id, request.estado(), principal != null ? principal.usuarioId() : null);
    }

    @PostMapping("/{id}/recordatorio")
    public CitaResponse enviarRecordatorio(@PathVariable UUID id) {
        return recordatorioCitaService.enviarAhora(id);
    }
}
