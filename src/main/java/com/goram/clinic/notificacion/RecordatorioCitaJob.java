package com.goram.clinic.notificacion;

import com.goram.clinic.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Corre a nivel de sistema (cruza todos los tenants), igual que
// SuscripcionRenovacionJob: bypass de RLS fijado ANTES de llamar al service
// (bean distinto, para que el proxy @Transactional aplique correctamente).
@Component
@RequiredArgsConstructor
@Slf4j
public class RecordatorioCitaJob {

    private final RecordatorioCitaService recordatorioCitaService;

    @Value("${recordatorios.horas-antes:24}")
    private int horasAntes;

    @Scheduled(cron = "${recordatorios.cron:0 */15 * * * *}")
    public void ejecutar() {
        TenantContext.set(null, true);
        try {
            int enviados = recordatorioCitaService.enviarPendientes(horasAntes);
            if (enviados > 0) {
                log.info("Recordatorios de cita enviados: {}", enviados);
            }
        } finally {
            TenantContext.clear();
        }
    }
}
