package com.goram.clinic.consulta.escriba;

import com.goram.clinic.asistente.LimiteAsistente;
import com.goram.clinic.common.ApiError;
import com.goram.clinic.consulta.ConsultaService;
import com.goram.clinic.security.JwtPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/consultas/escriba")
@RequiredArgsConstructor
public class EscribaClinicoController {

    private final EscribaClinicoService escriba;
    private final LimiteAsistente limite;

    public record Peticion(@NotNull UUID citaId, @NotBlank @Size(max = 30000) String transcripcion) {
    }

    @GetMapping("/estado")
    public Map<String, Boolean> estado() {
        return Map.of("disponible", escriba.disponible());
    }

    @PostMapping
    public ResponseEntity<?> ordenar(@Valid @RequestBody Peticion peticion, @AuthenticationPrincipal JwtPrincipal principal,
                                     HttpServletRequest request) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        if (!limite.permitido("escriba:" + principal.usuarioId())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new ApiError(Instant.now(), 429, "Too Many Requests",
                    "Ordenó muchas consultas en poco tiempo. Espere unos minutos.", request.getRequestURI()));
        }
        return ResponseEntity.ok(escriba.ordenar(peticion.citaId(), peticion.transcripcion()));
    }

    @ExceptionHandler(EscribaClinicoService.IaNoDisponibleException.class)
    public ResponseEntity<ApiError> iaNoDisponible(EscribaClinicoService.IaNoDisponibleException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError(Instant.now(), 503, "Service Unavailable", ex.getMessage(), request.getRequestURI()));
    }
}
