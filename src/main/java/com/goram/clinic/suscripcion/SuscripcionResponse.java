package com.goram.clinic.suscripcion;

import java.time.Instant;
import java.util.UUID;

public record SuscripcionResponse(
        UUID id,
        String planCodigo,
        String planNombre,
        String estado,
        Instant fechaInicio,
        Instant proximaFechaCobro) {

    public static SuscripcionResponse from(Suscripcion suscripcion) {
        return new SuscripcionResponse(
                suscripcion.getId(),
                suscripcion.getPlan().getCodigo(),
                suscripcion.getPlan().getNombre(),
                suscripcion.getEstado().name(),
                suscripcion.getFechaInicio(),
                suscripcion.getProximaFechaCobro());
    }
}
