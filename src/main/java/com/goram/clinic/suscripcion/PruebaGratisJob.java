package com.goram.clinic.suscripcion;

import com.goram.clinic.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada manana: correo a las clinicas en el dia 5 o 6 de su prueba gratis. Cruza clinicas (bypass de RLS). */
@Component
@RequiredArgsConstructor
public class PruebaGratisJob {

    private final PruebaGratis pruebaGratis;

    @Scheduled(cron = "${prueba.cron-avisos:0 0 9 * * *}", zone = "America/El_Salvador")
    public void ejecutar() {
        TenantContext.set(null, true);
        try {
            pruebaGratis.avisar();
        } finally {
            TenantContext.clear();
        }
    }
}
