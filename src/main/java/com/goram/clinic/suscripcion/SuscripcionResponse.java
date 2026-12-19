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
        Instant finGracia,
        // precioMensual ya es el que paga esta clinica; esto dice si es pactado
        boolean precioEspecial,
        BigDecimal precioPlan,
        // prueba gratis de 7 dias que todavia no ha pagado (vigente o vencida); null si no aplica
        Instant pruebaHasta) {

    public static SuscripcionResponse from(Suscripcion suscripcion, boolean requierePago) {
        boolean enGracia = suscripcion.getEstado() == EstadoSuscripcion.PENDIENTE_PAGO && !requierePago
                && !AccesoSuscripcion.enPrueba(suscripcion);
        // tras pagar, la suscripcion queda ACTIVA y ya no se habla de prueba
        boolean deCampana = suscripcion.getPruebaHasta() != null && suscripcion.getEstado() != EstadoSuscripcion.ACTIVA
                && suscripcion.getProximaFechaCobro().equals(suscripcion.getPruebaHasta());
        return new SuscripcionResponse(
                suscripcion.getId(),
                suscripcion.getPlan().getCodigo(),
                suscripcion.getPlan().getNombre(),
                CobroSuscripcion.precio(suscripcion),
                suscripcion.getEstado().name(),
                suscripcion.getFechaInicio(),
                suscripcion.getProximaFechaCobro(),
                requierePago,
                enGracia ? AccesoSuscripcion.finGracia(suscripcion) : null,
                suscripcion.getTenant().getPrecioEspecial() != null,
                suscripcion.getPlan().getPrecioMensual(),
                deCampana ? suscripcion.getPruebaHasta() : null);
    }
}
