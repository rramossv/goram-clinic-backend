package com.goram.clinic.pago;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** mensaje: lo que dijo la pasarela, para mostrarlo cuando el cobro falla. */
public record PagoResponse(
        UUID id,
        BigDecimal monto,
        BigDecimal cubiertoBilletera,
        String metodo,
        String estado,
        String referenciaPasarela,
        Instant creadoEn,
        String mensaje,
        // pago PENDIENTE de Wompi: a donde mandar a la clinica a pagar
        String enlacePago) {

    public static PagoResponse from(Pago pago) {
        return from(pago, null);
    }

    public static PagoResponse from(Pago pago, String mensaje) {
        return new PagoResponse(
                pago.getId(),
                pago.getMonto(),
                pago.getCubiertoBilletera(),
                pago.getMetodo(),
                pago.getEstado().name(),
                pago.getReferenciaPasarela(),
                pago.getCreadoEn(),
                mensaje,
                pago.getEstado() == EstadoPago.PENDIENTE ? pago.getEnlaceUrl() : null);
    }
}
