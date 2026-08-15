package com.goram.clinic.pago;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PagoResponse(
        UUID id,
        BigDecimal monto,
        String metodo,
        String estado,
        String referenciaPasarela,
        Instant creadoEn) {

    public static PagoResponse from(Pago pago) {
        return new PagoResponse(
                pago.getId(),
                pago.getMonto(),
                pago.getMetodo(),
                pago.getEstado().name(),
                pago.getReferenciaPasarela(),
                pago.getCreadoEn());
    }
}
