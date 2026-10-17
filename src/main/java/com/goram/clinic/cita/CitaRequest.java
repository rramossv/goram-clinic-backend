package com.goram.clinic.cita;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record CitaRequest(
        @NotNull UUID pacienteId,
        @NotNull UUID doctorId,
        @NotNull @Future Instant fechaHora,
        @Min(5) @Max(480) Integer duracionMinutos,
        @Size(max = 500) String motivo,
        // true cuando el usuario confirmo agendar fuera del horario de atencion
        Boolean fueraDeHorario) {
}
