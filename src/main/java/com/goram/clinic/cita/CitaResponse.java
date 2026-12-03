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
        Instant creadoEn,
        // V31: agenda en linea y confirmacion del paciente
        String origen,
        String pacienteTelefono,
        String pacienteEmail,
        String tokenPaciente,
        Instant confirmacionEnviadaEn,
        Instant confirmadaPorPacienteEn,
        Instant canceladaPorPacienteEn) {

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
                cita.getCreadoEn(),
                cita.getOrigen(),
                cita.getPaciente().getTelefono(),
                cita.getPaciente().getEmail(),
                cita.getTokenPaciente(),
                cita.getConfirmacionEnviadaEn(),
                cita.getConfirmadaPorPacienteEn(),
                cita.getCanceladaPorPacienteEn());
    }
}
