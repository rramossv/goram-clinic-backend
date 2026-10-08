package com.goram.clinic.servicio;

import java.math.BigDecimal;
import java.util.UUID;

public record ServicioResponse(UUID id, String nombre, BigDecimal precio, boolean activo) {

    public static ServicioResponse from(Servicio servicio) {
        return new ServicioResponse(servicio.getId(), servicio.getNombre(), servicio.getPrecio(), servicio.isActivo());
    }
}
