package com.goram.clinic.consulta;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// codigo es opcional: un diagnostico puede escribirse sin codigo CIE-10.
public record DiagnosticoItem(
        @Size(max = 10) String codigo,
        @NotBlank @Size(max = 255) String descripcion) {
}
