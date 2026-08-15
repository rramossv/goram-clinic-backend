package com.goram.clinic.factura;

import java.math.BigDecimal;

public record FacturaItemResponse(String descripcion, Integer cantidad, BigDecimal precioUnitario, BigDecimal subtotal) {

    public static FacturaItemResponse from(FacturaItem item) {
        return new FacturaItemResponse(item.getDescripcion(), item.getCantidad(), item.getPrecioUnitario(), item.getSubtotal());
    }
}
