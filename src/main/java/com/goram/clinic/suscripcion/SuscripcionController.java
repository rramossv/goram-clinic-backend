package com.goram.clinic.suscripcion;

import com.goram.clinic.pago.PagoResponse;
import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/suscripciones")
@RequiredArgsConstructor
public class SuscripcionController {

    private final SuscripcionService suscripcionService;
    private final CobroAutomatico cobroAutomatico;
    private final PruebaGratis pruebaGratis;

    /** Prueba gratis: dias que quedan y lo que ya uso (banner, bloqueo del dia 7). Libre aun bloqueada. */
    @GetMapping("/prueba")
    public PruebaGratis.Resumen prueba() {
        return pruebaGratis.resumen();
    }

    @GetMapping("/actual")
    public SuscripcionResponse actual() {
        return suscripcionService.obtenerActual();
    }

    @PostMapping("/cambiar-plan")
    public SuscripcionResponse cambiarPlan(@Valid @RequestBody CambiarPlanRequest request,
                                           @AuthenticationPrincipal JwtPrincipal principal) {
        return suscripcionService.cambiarPlan(request.planCodigo(), principal.rol());
    }

    @PostMapping("/pagar")
    public PagoResponse pagar() {
        return suscripcionService.pagar();
    }

    @GetMapping("/cobro-automatico")
    public CobroAutomatico.Estado cobroAutomatico() {
        return cobroAutomatico.estado();
    }

    @PostMapping("/cobro-automatico")
    public CobroAutomatico.Estado activarCobroAutomatico(@AuthenticationPrincipal JwtPrincipal principal) {
        return cobroAutomatico.activar(principal.rol());
    }

    @DeleteMapping("/cobro-automatico")
    public CobroAutomatico.Estado desactivarCobroAutomatico(@AuthenticationPrincipal JwtPrincipal principal) {
        return cobroAutomatico.desactivar(principal.rol());
    }
}
