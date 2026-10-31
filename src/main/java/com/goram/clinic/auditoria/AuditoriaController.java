package com.goram.clinic.auditoria;

import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.security.JwtPrincipal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Solo el administrador de la clinica revisa quien hizo que.
@RestController
@RequestMapping("/api/v1/auditoria")
@RequiredArgsConstructor
public class AuditoriaController {

    private final AuditoriaService auditoria;

    @GetMapping
    public List<AuditoriaService.Evento> buscar(@RequestParam(required = false) UUID pacienteId,
                                                @RequestParam(required = false) UUID usuarioId,
                                                @RequestParam(defaultValue = "90") int dias,
                                                @RequestParam(defaultValue = "200") int limite,
                                                @AuthenticationPrincipal JwtPrincipal principal) {
        if (!"ADMIN_CLINICA".equals(principal.rol())) {
            throw new ForbiddenException("Solo el administrador de la clínica puede ver el registro de actividad");
        }
        Instant desde = Instant.now().minus(Math.max(1, Math.min(dias, 3650)), ChronoUnit.DAYS);
        return auditoria.buscar(pacienteId, usuarioId, desde, limite);
    }
}
