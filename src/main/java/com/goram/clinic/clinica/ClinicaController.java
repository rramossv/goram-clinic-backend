package com.goram.clinic.clinica;

import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/clinica")
@RequiredArgsConstructor
public class ClinicaController {

    private final ClinicaService clinicaService;

    @GetMapping
    public ClinicaResponse obtener() {
        return clinicaService.obtener();
    }

    @PutMapping("/logo")
    public ClinicaResponse actualizarLogo(@RequestBody LogoRequest request,
                                          @AuthenticationPrincipal JwtPrincipal principal) {
        return clinicaService.actualizarLogo(request.logoImagen(), principal.rol());
    }

    public record LogoRequest(String logoImagen) {
    }

    @PutMapping
    public ClinicaResponse actualizar(@Valid @RequestBody ClinicaRequest request,
                                      @AuthenticationPrincipal JwtPrincipal principal) {
        return clinicaService.actualizar(request, principal.rol());
    }
}
