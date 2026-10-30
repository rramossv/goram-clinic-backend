package com.goram.clinic.suscripcion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * requierePago: el sistema esta bloqueado hasta pagar. finGracia: con la
 * renovacion pendiente, hasta cuando se puede seguir trabajando (null si no
 * aplica).
 */
public record SuscripcionResponse(
        UUID id,
        String planCodigo,
        String planNombre,
        BigDecimal precioMensual,
        String estado,
        Instant fechaInicio,
        Instant proximaFechaCobro,
        boolean requierePago,
        Instant finGracia) {

    public static SuscripcionResponse from(Suscripcion suscripcion, boolean requierePago) {
        boolean enGracia = suscripcion.getEstado() == EstadoSuscripcion.PENDIENTE_PAGO && !requierePago;
        return new SuscripcionResponse(
                suscripcion.getId(),
                suscripcion.getPlan().getCodigo(),
                suscripcion.getPlan().getNombre(),
                suscripcion.getPlan().getPrecioMensual(),
                suscripcion.getEstado().name(),
                suscripcion.getFechaInicio(),
                suscripcion.getProximaFechaCobro(),
                requierePago,
                enGracia ? AccesoSuscripcion.finGracia(suscripcion) : null);
    }
}
