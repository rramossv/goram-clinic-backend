package com.goram.clinic.suscripcion;

import jakarta.validation.constraints.NotBlank;

public record CambiarPlanRequest(@NotBlank String planCodigo) {
}
