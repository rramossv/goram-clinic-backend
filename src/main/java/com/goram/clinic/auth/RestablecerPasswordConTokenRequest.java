package com.goram.clinic.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RestablecerPasswordConTokenRequest(
        @NotBlank String token,
        @NotBlank @Size(min = 8, max = 100) String passwordNueva) {
}
