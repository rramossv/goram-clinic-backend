package com.goram.clinic.notacredito;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record NotaCreditoResponse(UUID id, UUID facturaId, String motivo, BigDecimal monto, Instant creadoEn) {

    public static NotaCreditoResponse from(NotaCredito notaCredito) {
        return new NotaCreditoResponse(
                notaCredito.getId(),
                notaCredito.getFactura().getId(),
                notaCredito.getMotivo(),
                notaCredito.getMonto(),
                notaCredito.getCreadoEn());
    }
}
