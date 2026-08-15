package com.goram.clinic.suscripcion;

import com.goram.clinic.pago.PagoResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/suscripciones")
@RequiredArgsConstructor
public class SuscripcionController {

    private final SuscripcionService suscripcionService;

    @GetMapping("/actual")
    public SuscripcionResponse actual() {
        return suscripcionService.obtenerActual();
    }

    @PostMapping("/pagar")
    public PagoResponse pagar() {
        return suscripcionService.pagar();
    }
}
