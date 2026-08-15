package com.goram.clinic.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RestablecerPasswordRequest(
        @NotBlank @Size(min = 8, max = 100) String passwordNueva) {
}
