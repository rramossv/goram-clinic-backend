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
 * Sin dias de prueba: una clinica usa el sistema solo con la suscripcion al
 * dia. Si una renovacion mensual falla (tarjeta vencida, fondos), tiene
 * DIAS_GRACIA para actualizar el pago antes de quedar bloqueada; una clinica
 * con tarjeta afiliada tiene 24 horas mientras se confirma el primer cargo.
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
            case PENDIENTE_PAGO -> pagoRepository.existsBySuscripcionIdAndEstado(s.getId(), EstadoPago.EXITOSO)
                    ? !finGracia(s).isAfter(Instant.now())
                    : !primerCobroEnEspera(s);
        };
    }

    public static boolean primerCobroEnEspera(Suscripcion s) {
        return s.getRecurrenteId() != null && s.getRecurrenteAfiliadoEn() != null
                && s.getRecurrenteAfiliadoEn().plus(1, ChronoUnit.DAYS).isAfter(Instant.now());
    }

    /** Hasta cuando puede seguir trabajando una clinica con la renovacion pendiente. */
    public static Instant finGracia(Suscripcion s) {
        return s.getProximaFechaCobro().plus(DIAS_GRACIA, ChronoUnit.DAYS);
    }

    public void olvidar(UUID tenantId) {
        cache.remove(tenantId);
    }
}
