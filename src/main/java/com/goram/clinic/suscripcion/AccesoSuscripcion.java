package com.goram.clinic.suscripcion;

import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.PagoRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Una clinica usa el sistema con la suscripcion al dia, o durante su prueba
 * gratis de 7 dias si llego por la campana (sin tarjeta). Si una renovacion mensual falla (tarjeta vencida, fondos), tiene
 * DIAS_GRACIA para actualizar el pago antes de quedar bloqueada; una clinica
 * que nunca pago no tiene gracia.
 */
@Service
@RequiredArgsConstructor
public class AccesoSuscripcion {

    public static final int DIAS_GRACIA = 3;
    private static final long CACHE_SEGUNDOS = 30;

    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    // la respuesta se recuerda unos segundos: este chequeo corre en cada peticion
    private record Recordado(boolean requiere, Instant hasta) {
    }

    private final Map<UUID, Recordado> cache = new ConcurrentHashMap<>();

    @Transactional(readOnly = true)
    public boolean requierePago(UUID tenantId) {
        Recordado r = cache.get(tenantId);
        if (r != null && r.hasta().isAfter(Instant.now())) {
            return r.requiere();
        }
        boolean requiere = suscripcionRepository.findByTenantId(tenantId).map(this::requierePago).orElse(true);
        cache.put(tenantId, new Recordado(requiere, Instant.now().plusSeconds(CACHE_SEGUNDOS)));
        return requiere;
    }

    public boolean requierePago(Suscripcion s) {
        return switch (s.getEstado()) {
            case ACTIVA -> false;
            case SUSPENDIDA, CANCELADA -> true;
            case PENDIENTE_PAGO -> !enPrueba(s) && !pagoRepository.existsBySuscripcionIdAndEstado(s.getId(), EstadoPago.EXITOSO)
                    || Instant.now().isAfter(finGracia(s));
        };
    }

    /** Dentro de la prueba gratis y todavia sin pagar el primer mes. */
    public static boolean enPrueba(Suscripcion s) {
        return s.getEstado() == EstadoSuscripcion.PENDIENTE_PAGO && s.getPruebaHasta() != null
                && Instant.now().isBefore(s.getPruebaHasta());
    }

    /** Hasta cuando puede seguir trabajando una clinica con la renovacion pendiente. */
    public static Instant finGracia(Suscripcion s) {
        return s.getProximaFechaCobro().plus(DIAS_GRACIA, ChronoUnit.DAYS);
    }

    public void olvidar(UUID tenantId) {
        cache.remove(tenantId);
    }
}
