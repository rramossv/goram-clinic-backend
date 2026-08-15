package com.goram.clinic.pago;

public record ResultadoCobro(boolean exitoso, String referencia, String mensaje) {
}
