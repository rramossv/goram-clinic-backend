package com.goram.clinic.pago;

import java.math.BigDecimal;

// Abstraccion sobre la pasarela de cobro (Wompi/Pagadito, ver CLAUDE.md
// seccion 7). Mientras no haya credenciales conectadas, la unica
// implementacion activa es ProcesadorPagoSimulado; el resto del sistema
// (SuscripcionService, el job de renovacion) no depende de cual sea.
public interface ProcesadorPago {

    ResultadoCobro cobrar(BigDecimal monto, String descripcion);

    String nombre();
}
