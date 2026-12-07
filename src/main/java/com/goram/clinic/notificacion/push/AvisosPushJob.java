package com.goram.clinic.notificacion.push;

import com.goram.clinic.agenda.DisponibilidadService;
import com.goram.clinic.cita.CitaLlegoEvent;
import com.goram.clinic.tenancy.TenantContext;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// Cruza todos los tenants: el bypass de RLS se fija antes de llamar al
// service (bean distinto, para que @Transactional abra la conexion despues).
@Component
@RequiredArgsConstructor
@Slf4j
public class AvisosPushJob {

    private final AvisosPushService avisos;

    @Scheduled(fixedDelayString = "${push.intervalo-ms:60000}", initialDelay = 20000)
    public void proximasCitas() {
        TenantContext.set(null, true);
        try {
            int n = avisos.avisarProximasCitas(Instant.now());
            if (n > 0) {
                log.info("Avisos push de cita enviados: {}", n);
            }
        } finally {
            TenantContext.clear();
        }
    }

    // cada hora a los :30; el servicio elige las clinicas donde son las 6:30 a. m.
    @Scheduled(cron = "${push.cron-resumen:0 30 * * * *}", zone = "America/El_Salvador")
    public void resumenDiario() {
        TenantContext.set(null, true);
        try {
            int n = avisos.enviarResumenDiario(java.time.Instant.now());
            log.info("Resumenes diarios push enviados: {}", n);
        } finally {
            TenantContext.clear();
        }
    }

    // Despues del commit: el aviso solo sale si la llegada quedo guardada. Corre
    // en el hilo de la request, que ya tiene el contexto del tenant; un fallo
    // al avisar nunca debe deshacer ni romper el cambio de estado.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void pacienteLlego(CitaLlegoEvent evento) {
        try {
            avisos.avisarLlegada(evento.citaId(), evento.marcadoPor());
        } catch (Exception e) {
            log.warn("No se pudo avisar la llegada del paciente", e);
        }
    }
}
