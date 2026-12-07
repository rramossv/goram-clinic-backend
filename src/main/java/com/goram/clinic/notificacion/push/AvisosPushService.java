package com.goram.clinic.notificacion.push;

import com.goram.clinic.agenda.DisponibilidadService;
import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.usuario.Usuario;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Los avisos que le ahorran al medico estar pendiente de la agenda. */
@Service
@RequiredArgsConstructor
public class AvisosPushService {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", new Locale("es", "SV"));
    private static final List<EstadoCita> POR_ATENDER = List.of(EstadoCita.PROGRAMADA, EstadoCita.CONFIRMADA, EstadoCita.EN_ESPERA);

    private final CitaRepository citaRepository;
    private final PushService pushService;

    private static java.time.ZoneId zona(Cita cita) {
        return cita.getTenant() == null ? DisponibilidadService.ZONA : cita.getTenant().zona();
    }

    private static String hora(Cita cita) {
        return cita.getFechaHora().atZone(zona(cita)).format(HORA);
    }

    /** "En 15 min: Ana Martínez" — corre cada minuto con contexto de super admin. */
    @Transactional
    public int avisarProximasCitas(Instant ahora) {
        List<Cita> proximas = citaRepository.findProximasSinAvisoPush(POR_ATENDER, ahora, ahora.plus(2, ChronoUnit.HOURS));
        int enviados = 0;
        for (Cita cita : proximas) {
            Usuario doctor = cita.getDoctor();
            int minutos = doctor.getAvisoCitaMinutos();
            long faltan = Duration.between(ahora, cita.getFechaHora()).toMinutes();
            if (minutos <= 0 || faltan > minutos) {
                continue;
            }
            String motivo = cita.getMotivo() != null ? cita.getMotivo() : "Consulta";
            String titulo = (faltan <= 1 ? "Ahora: " : "En " + faltan + " min: ") + cita.getPaciente().getNombre();
            String cuerpo = hora(cita) + " · " + motivo
                    + (cita.getEstado() == EstadoCita.EN_ESPERA ? " · ya está en sala de espera" : "");
            pushService.enviarAUsuario(doctor.getId(), new PushService.Mensaje(titulo, cuerpo, "/atencion/" + cita.getId(), "cita-" + cita.getId()));
            cita.setAvisoPushEnviadoEn(ahora);
            enviados++;
        }
        return enviados;
    }

    /**
     * Resumen de la manana: cuantas citas hay y con quien empieza el dia. El
     * job corre cada hora; a cada clinica le toca cuando en su zona son las
     * 6 a. m. (todas las zonas soportadas tienen horas enteras).
     */
    @Transactional
    public int enviarResumenDiario(Instant ahora) {
        Map<UUID, List<Cita>> porDoctor = citaRepository.findDelDia(List.of(EstadoCita.PROGRAMADA, EstadoCita.CONFIRMADA),
                        ahora.minus(2, ChronoUnit.HOURS), ahora.plus(26, ChronoUnit.HOURS)).stream()
                .filter(c -> {
                    var local = ahora.atZone(zona(c));
                    return local.getHour() == 6 && c.getFechaHora().atZone(zona(c)).toLocalDate().equals(local.toLocalDate());
                })
                .collect(Collectors.groupingBy(c -> c.getDoctor().getId()));
        int enviados = 0;
        for (List<Cita> citas : porDoctor.values()) {
            Usuario doctor = citas.get(0).getDoctor();
            if (!doctor.isResumenDiario()) {
                continue;
            }
            Cita primera = citas.get(0);
            String titulo = "Buenos días: hoy tiene " + citas.size() + (citas.size() == 1 ? " cita" : " citas");
            String cuerpo = "La primera a las " + hora(primera) + " con " + primera.getPaciente().getNombre()
                    + (citas.size() > 1 ? "; la última a las " + hora(citas.get(citas.size() - 1)) : "") + ".";
            pushService.enviarAUsuario(doctor.getId(), new PushService.Mensaje(titulo, cuerpo, "/panel", "resumen-" + primera.getFechaHora().atZone(zona(primera)).toLocalDate()));
            enviados++;
        }
        return enviados;
    }

    /** La recepcion marco la llegada: el medico se entera en su telefono. */
    @Transactional(readOnly = true)
    public void avisarLlegada(UUID citaId, UUID quienMarco) {
        citaRepository.findById(citaId).ifPresent(cita -> {
            Usuario doctor = cita.getDoctor();
            if (!doctor.isAvisoLlegada() || doctor.getId().equals(quienMarco)) {
                return;
            }
            pushService.enviarAUsuario(doctor.getId(), new PushService.Mensaje(
                    cita.getPaciente().getNombre() + " llegó",
                    "Está en sala de espera · cita de las " + hora(cita),
                    "/atencion/" + cita.getId(),
                    "llegada-" + cita.getId()));
        });
    }
}
