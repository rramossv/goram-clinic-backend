package com.goram.clinic.servicio;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ServicioRequest(
        @NotBlank @Size(max = 255) String nombre,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal precio) {
}
