package com.goram.clinic.cita;

import jakarta.validation.constraints.NotNull;

public record CambiarEstadoRequest(@NotNull EstadoCita estado) {
}
