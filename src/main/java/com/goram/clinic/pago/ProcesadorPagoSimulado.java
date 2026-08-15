package com.goram.clinic.pago;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;

// Activo mientras no se conecten credenciales reales de Wompi/Pagadito.
// Siempre aprueba el cobro con una referencia falsa.
@Component
public class ProcesadorPagoSimulado implements ProcesadorPago {

    @Override
    public ResultadoCobro cobrar(BigDecimal monto, String descripcion) {
        String referencia = "SIMULADO-" + UUID.randomUUID();
        return new ResultadoCobro(true, referencia, "Cobro simulado aprobado");
    }

    @Override
    public String nombre() {
        return "SIMULADO";
    }
}
