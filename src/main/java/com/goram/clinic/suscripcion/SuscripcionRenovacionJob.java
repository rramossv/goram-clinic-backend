package com.goram.clinic.suscripcion;

import com.goram.clinic.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Corre a nivel de sistema (cruza todos los tenants), como el bootstrap de
// registro/login: necesita el bypass de RLS via TenantContext, fijado ANTES
// de llamar a SuscripcionRenovacionService (bean distinto -> el proxy
// @Transactional de ese servicio si aplica correctamente).
@Component
@RequiredArgsConstructor
public class SuscripcionRenovacionJob {

    private final SuscripcionRenovacionService suscripcionRenovacionService;

    @Scheduled(cron = "${suscripciones.cron-renovacion:0 0 3 * * *}")
    public void ejecutar() {
        TenantContext.set(null, true);
        try {
            suscripcionRenovacionService.renovarActivasVencidas();
            suscripcionRenovacionService.suspenderPendientesVencidas();
        } finally {
            TenantContext.clear();
        }
    }
}
