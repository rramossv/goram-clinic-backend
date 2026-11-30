package com.goram.clinic.pago;

public enum EstadoPago {
    EXITOSO,
    FALLIDO,
    // enlace de pago de Wompi creado, esperando que la clinica pague
    PENDIENTE
}
