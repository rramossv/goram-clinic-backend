package com.goram.clinic.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ActualizarUsuarioRequest(
        @NotBlank @Size(max = 255) String nombre,
        @NotNull Rol rol,
        // solo cuenta para ADMIN_CLINICA (un DOCTOR siempre atiende)
        Boolean atiendePacientes) {
}
