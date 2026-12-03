package com.goram.clinic.notificacion;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.CitaResponse;
import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.NotFoundException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecordatorioCitaService {

    private static final ZoneId ZONA_SV = ZoneId.of("America/El_Salvador");
    private static final DateTimeFormatter FORMATO_FECHA =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'a las' HH:mm", Locale.of("es", "SV")).withZone(ZONA_SV);

    private final CitaRepository citaRepository;
    private final EmailSender emailSender;

    @org.springframework.beans.factory.annotation.Value("${frontend.url:http://localhost:5173}")
    private String frontendUrl;

    // Corre desde el job cruzando todos los tenants (bypass de RLS ya fijado
    // por el caller, igual que SuscripcionRenovacionJob). Recorre todas las
    // citas pendientes de recordatorio, no solo una.
    @Transactional
    public int enviarPendientes(int horasAntes) {
        Instant ahora = Instant.now();
        Instant limite = ahora.plus(horasAntes, ChronoUnit.HOURS);
        List<Cita> pendientes = citaRepository.findPendientesDeRecordatorio(ahora, limite);

        int enviados = 0;
        for (Cita cita : pendientes) {
            String email = cita.getPaciente().getEmail();
            if (email == null || email.isBlank()) {
                // Sin email no hay como avisar; se marca igual para no
                // reintentar esta misma cita en cada corrida del job.
                cita.setRecordatorioEnviadoEn(ahora);
                citaRepository.save(cita);
                continue;
            }
            enviarRecordatorio(cita, email);
            cita.setRecordatorioEnviadoEn(ahora);
            citaRepository.save(cita);
            enviados++;
        }
        return enviados;
    }

    // Endpoint manual: el personal de la clinica puede forzar el envio de
    // una cita puntual sin esperar a que entre en la ventana automatica.
    @Transactional
    public CitaResponse enviarAhora(UUID citaId) {
        Cita cita = citaRepository.findById(citaId)
                .orElseThrow(() -> new NotFoundException("Cita no encontrada: " + citaId));

        String email = cita.getPaciente().getEmail();
        if (email == null || email.isBlank()) {
            throw new BadRequestException("El paciente no tiene un correo registrado");
        }

        enviarRecordatorio(cita, email);
        cita.setRecordatorioEnviadoEn(Instant.now());
        return CitaResponse.from(citaRepository.save(cita));
    }

    private void enviarRecordatorio(Cita cita, String email) {
        String nombreClinica = cita.getTenant().getNombre();
        String fecha = FORMATO_FECHA.format(cita.getFechaHora());
        String asunto = "Recordatorio de su cita en " + nombreClinica;
        String cuerpo = """
                <p>Hola %s,</p>
                <p>Le recordamos su cita en <strong>%s</strong> el <strong>%s</strong> con %s.</p>
                <p><a href="%s">Confirmar o cancelar mi cita</a></p>
                <p>Si necesita reprogramar, comuníquese directamente con la clínica.</p>
                """.formatted(cita.getPaciente().getNombre(), nombreClinica, fecha, cita.getDoctor().getNombre(),
                frontendUrl + "/cita/" + cita.getTokenPaciente());

        emailSender.enviar(email, asunto, cuerpo);
    }
}
