package com.goram.clinic.agenda;

import com.goram.clinic.common.ConflictException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DisponibilidadService {

    // Hora de El Salvador: la de GoRam (cobros) y la de toda clinica sin otra
    // zona. Cada clinica valida su horario con su propia zona (Tenant.zona()).
    public static final ZoneId ZONA = ZoneId.of("America/El_Salvador");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", new Locale("es", "SV"));

    private final HorarioAtencionRepository horarioRepository;
    private final BloqueoAgendaRepository bloqueoRepository;

    /**
     * Un bloqueo (vacaciones, congreso) impide agendar siempre. Fuera del
     * horario de atencion solo se agenda si el usuario lo confirmo. Un medico
     * sin horario configurado atiende cuando sea, como hasta ahora.
     */
    public void validar(UUID doctorId, Instant inicio, Instant fin, boolean confirmadoFueraDeHorario) {
        validar(doctorId, inicio, fin, confirmadoFueraDeHorario, ZONA);
    }

    public void validar(UUID doctorId, Instant inicio, Instant fin, boolean confirmadoFueraDeHorario, ZoneId zona) {
        List<BloqueoAgenda> bloqueos = bloqueoRepository.cruzados(doctorId, inicio, fin);
        if (!bloqueos.isEmpty()) {
            String motivo = bloqueos.get(0).getMotivo();
            throw new ConflictException("El doctor no atiende en ese horario" + (motivo != null ? ": " + motivo : ""));
        }
        if (confirmadoFueraDeHorario) {
            return;
        }
        List<HorarioAtencion> horario = horarioRepository.findByDoctorIdOrderByDiaSemanaAscHoraInicioAsc(doctorId);
        if (horario.isEmpty()) {
            return;
        }
        ZonedDateTime desde = inicio.atZone(zona);
        ZonedDateTime hasta = fin.atZone(zona);
        boolean dentro = desde.toLocalDate().equals(hasta.toLocalDate()) && horario.stream().anyMatch(h ->
                h.getDiaSemana() == desde.getDayOfWeek().getValue()
                        && !desde.toLocalTime().isBefore(h.getHoraInicio())
                        && !hasta.toLocalTime().isAfter(h.getHoraFin()));
        if (!dentro) {
            List<HorarioAtencion> delDia = horario.stream().filter(h -> h.getDiaSemana() == desde.getDayOfWeek().getValue()).toList();
            String detalle = delDia.isEmpty()
                    ? "ese día no está en el horario de atención"
                    : "el horario de ese día es " + delDia.stream()
                            .map(h -> h.getHoraInicio().format(HORA) + " a " + h.getHoraFin().format(HORA))
                            .reduce((a, b) -> a + " y " + b).orElse("");
            throw new FueraDeHorarioException("La cita queda fuera del horario de atención: " + detalle);
        }
    }
}
