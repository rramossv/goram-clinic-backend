package com.goram.clinic.cita;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

// Paciente que llega sin cita: entra de una vez a la sala de espera, al final de la fila.
public record SinCitaRequest(
        @NotNull UUID pacienteId,
        @NotNull UUID doctorId,
        @Size(max = 500) String motivo) {
}
