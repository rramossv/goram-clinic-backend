package com.goram.clinic.consulta;

import com.goram.clinic.cita.Cita;
import java.time.Instant;
import java.util.UUID;

public record ConsultaResponse(
        UUID id,
        UUID citaId,
        UUID pacienteId,
        String pacienteNombre,
        UUID doctorId,
        String doctorNombre,
        String notas,
        String diagnostico,
        String receta,
        Instant creadoEn) {

    public static ConsultaResponse from(Consulta consulta) {
        Cita cita = consulta.getCita();
        return new ConsultaResponse(
                consulta.getId(),
                cita.getId(),
                cita.getPaciente().getId(),
                cita.getPaciente().getNombre(),
                cita.getDoctor().getId(),
                cita.getDoctor().getNombre(),
                consulta.getNotas(),
                consulta.getDiagnostico(),
                consulta.getReceta(),
                consulta.getCreadoEn());
    }
}
