package com.goram.clinic.cita;

import java.time.Instant;
import java.util.UUID;

public record CitaResponse(
        UUID id,
        UUID pacienteId,
        String pacienteNombre,
        UUID doctorId,
        String doctorNombre,
        Instant fechaHora,
        int duracionMinutos,
        String estado,
        String motivo,
        boolean recordatorioEnviado,
        Instant llegadaEn,
        Instant atencionInicioEn,
        Instant creadoEn) {

    public static CitaResponse from(Cita cita) {
        return new CitaResponse(
                cita.getId(),
                cita.getPaciente().getId(),
                cita.getPaciente().getNombre(),
                cita.getDoctor().getId(),
                cita.getDoctor().getNombre(),
                cita.getFechaHora(),
                cita.getDuracionMinutos(),
                cita.getEstado().name(),
                cita.getMotivo(),
                cita.getRecordatorioEnviadoEn() != null,
                cita.getLlegadaEn(),
                cita.getAtencionInicioEn(),
                cita.getCreadoEn());
    }
}
