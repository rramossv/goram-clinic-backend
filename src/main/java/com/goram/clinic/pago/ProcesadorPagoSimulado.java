package com.goram.clinic.pago;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Activo mientras no se conecten credenciales reales de Wompi/Pagadito.
// Solo aprueba si PAGOS_SIMULADOS=true (desarrollo y demostracion): en
// produccion, sin pasarela real, rechaza para que nadie active una clinica
// sin pagar.
@Component
public class ProcesadorPagoSimulado implements ProcesadorPago {

    static final String SIN_PASARELA = "El pago con tarjeta en línea se habilita en los próximos días. "
            + "Escríbanos a goramclinic.app@gmail.com y activamos su cuenta hoy mismo.";

    private final boolean aprobar;

    public ProcesadorPagoSimulado(@Value("${pagos.simulados:false}") boolean aprobar) {
        this.aprobar = aprobar;
    }

    @Override
    public ResultadoCobro cobrar(BigDecimal monto, String descripcion) {
        if (!aprobar) {
            return new ResultadoCobro(false, null, SIN_PASARELA);
        }
        return new ResultadoCobro(true, "SIMULADO-" + UUID.randomUUID(), "Cobro simulado aprobado");
    }

    @Override
    public String nombre() {
        return aprobar ? "SIMULADO" : "SIN_PASARELA";
    }
}
