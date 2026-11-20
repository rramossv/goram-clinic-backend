package com.goram.clinic.suscripcion;

import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.ProcesadorPago;
import com.goram.clinic.pago.ResultadoCobro;
import com.goram.clinic.referido.BilleteraService;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Un cobro de mensualidad, el mismo para el primer pago y para las
 * renovaciones: primero se usa el saldo de la billetera de referidos y solo
 * la diferencia va a la tarjeta. Si el saldo cubre todo, no se toca la
 * tarjeta. Con el pago exitoso se premia a quien invito a esta clinica.
 */
@Component
@RequiredArgsConstructor
public class CobroSuscripcion {

    public static final String METODO_BILLETERA = "BILLETERA";

    private final PagoRepository pagoRepository;
    private final ProcesadorPago procesadorPago;
    private final BilleteraService billetera;

    public record Resultado(Pago pago, ResultadoCobro cobro) {
        public boolean exitoso() {
            return cobro.exitoso();
        }
    }

    public Resultado cobrar(Suscripcion suscripcion, String concepto) {
        UUID tenantId = suscripcion.getTenant().getId();
        BigDecimal precio = suscripcion.getPlan().getPrecioMensual();

        billetera.bloquear(tenantId);
        BigDecimal deBilletera = billetera.saldo(tenantId).max(BigDecimal.ZERO).min(precio);
        BigDecimal aTarjeta = precio.subtract(deBilletera);

        ResultadoCobro cobro = aTarjeta.signum() > 0
                ? procesadorPago.cobrar(aTarjeta, concepto)
                : new ResultadoCobro(true, null, "Cubierto con el saldo de su billetera");

        Pago pago = pagoRepository.save(Pago.builder()
                .tenant(suscripcion.getTenant())
                .suscripcion(suscripcion)
                .monto(aTarjeta)
                .cubiertoBilletera(cobro.exitoso() ? deBilletera : BigDecimal.ZERO)
                .metodo(aTarjeta.signum() > 0 ? procesadorPago.nombre() : METODO_BILLETERA)
                .estado(cobro.exitoso() ? EstadoPago.EXITOSO : EstadoPago.FALLIDO)
                .referenciaPasarela(cobro.referencia())
                .build());

        if (cobro.exitoso()) {
            if (deBilletera.signum() > 0) {
                billetera.descontar(tenantId, deBilletera, "Aplicado a su mensualidad del plan " + suscripcion.getPlan().getNombre(), pago.getId());
            }
            billetera.acreditarReferido(tenantId, pago.getId());
        }
        return new Resultado(pago, cobro);
    }
}
