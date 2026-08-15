package com.goram.clinic.factura;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record FacturaItemRequest(
        @NotBlank @Size(max = 255) String descripcion,
        @NotNull @Min(1) Integer cantidad,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal precioUnitario) {
}
