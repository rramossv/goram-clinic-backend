package com.goram.clinic.notacredito;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record NotaCreditoRequest(@NotNull UUID facturaId, @NotBlank @Size(max = 500) String motivo) {
}
