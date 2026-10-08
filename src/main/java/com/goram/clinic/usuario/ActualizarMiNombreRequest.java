package com.goram.clinic.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ActualizarMiNombreRequest(@NotBlank @Size(max = 255) String nombre) {
}
