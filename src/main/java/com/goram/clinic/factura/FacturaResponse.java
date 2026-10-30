package com.goram.clinic.factura;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FacturaResponse(
        UUID id,
        UUID pacienteId,
        String pacienteNombre,
        String tipoDte,
        BigDecimal subtotal,
        BigDecimal iva,
        BigDecimal total,
        String estado,
        List<FacturaItemResponse> items,
        Instant creadoEn,
        String modoIva) {

    public static FacturaResponse from(Factura factura) {
        return new FacturaResponse(
                factura.getId(),
                factura.getPaciente().getId(),
                factura.getPaciente().getNombre(),
                factura.getTipoDte().name(),
                factura.getSubtotal(),
                factura.getIva(),
                factura.getTotal(),
                factura.getEstado().name(),
                factura.getItems().stream().map(FacturaItemResponse::from).toList(),
                factura.getCreadoEn(),
                factura.getModoIva().name());
    }
}
