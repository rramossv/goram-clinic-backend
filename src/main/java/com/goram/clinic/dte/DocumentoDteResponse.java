package com.goram.clinic.dte;

import java.time.Instant;
import java.util.UUID;

public record DocumentoDteResponse(
        UUID id,
        UUID facturaId,
        String codigoGeneracion,
        String numeroControl,
        String selloRecepcion,
        String estado,
        String ambiente,
        Instant creadoEn) {

    public static DocumentoDteResponse from(DocumentoTributarioElectronico documento) {
        return new DocumentoDteResponse(
                documento.getId(),
                documento.getFactura().getId(),
                documento.getCodigoGeneracion(),
                documento.getNumeroControl(),
                documento.getSelloRecepcion(),
                documento.getEstado().name(),
                documento.getAmbiente(),
                documento.getCreadoEn());
    }
}
