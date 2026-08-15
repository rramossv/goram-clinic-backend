package com.goram.clinic.common;

import jakarta.validation.constraints.NotNull;

public record CambiarActivoRequest(@NotNull Boolean activo) {
}
