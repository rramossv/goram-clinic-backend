package com.goram.clinic.notificacion;

import com.goram.clinic.agenda.AgendaEnLineaService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// La manana de la cita (desde las 7:00 a. m.) se le pide al paciente que
// confirme. El servicio fija el contexto de sistema por su cuenta.
@Component
@RequiredArgsConstructor
@Slf4j
public class ConfirmacionCitaJob {

    private final AgendaEnLineaService agendaEnLineaService;

    @Scheduled(cron = "${confirmaciones.cron:0 */10 * * * *}", zone = "America/El_Salvador")
    public void ejecutar() {
        try {
            int enviados = agendaEnLineaService.enviarConfirmacionesDelDia(Instant.now());
            if (enviados > 0) {
                log.info("Correos de confirmacion de cita enviados: {}", enviados);
            }
        } catch (RuntimeException ex) {
            log.warn("Fallo el envio de confirmaciones de cita: {}", ex.getMessage());
        }
    }
}
