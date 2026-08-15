package com.goram.clinic.consulta;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ConsultaRequest(
        @NotNull UUID citaId,
        String notas,
        String diagnostico,
        String receta) {
}
