package com.goram.clinic.suscripcion;

import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.ProcesadorPago;
import com.goram.clinic.pago.ResultadoCobro;
import com.goram.clinic.pago.wompi.WompiCliente;
import com.goram.clinic.referido.BilleteraService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Un cobro de mensualidad, el mismo para el primer pago y para las
 * renovaciones: primero se usa el saldo de la billetera de referidos y solo
 * la diferencia se cobra. Si el saldo cubre todo, no se cobra nada.
 *
 * Con Wompi conectado el cobro no es inmediato: se crea un pago PENDIENTE
 * con su enlace de pago y ConfirmacionPago lo completa cuando Wompi avisa.
 * Sin Wompi se usa el procesador simulado (desarrollo y demostracion).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CobroSuscripcion {

    public static final String METODO_BILLETERA = "BILLETERA";
    public static final String METODO_WOMPI = "WOMPI";
    /** Un enlace sin pagar se reutiliza mientras el monto no cambie. */
    private static final int DIAS_ENLACE = 7;

    private final PagoRepository pagoRepository;
    private final ProcesadorPago procesadorPago;
    private final BilleteraService billetera;
    private final WompiCliente wompi;

    @Value("${frontend.url:http://localhost:5173}")
    private String urlFrontend;

    @Value("${wompi.url-publica:http://localhost:5173}")
    private String urlPublica;

    public record Resultado(Pago pago, ResultadoCobro cobro) {
        public boolean exitoso() {
            return pago.getEstado() == EstadoPago.EXITOSO;
        }

        public boolean pendiente() {
            return pago.getEstado() == EstadoPago.PENDIENTE;
        }
    }

    /** La mensualidad de esta clinica: su precio especial o el del plan. */
    public static BigDecimal precio(Suscripcion suscripcion) {
        BigDecimal especial = suscripcion.getTenant().getPrecioEspecial();
        return especial != null ? especial : suscripcion.getPlan().getPrecioMensual();
    }

    public Resultado cobrar(Suscripcion suscripcion, String concepto) {
        UUID tenantId = suscripcion.getTenant().getId();
        BigDecimal precio = precio(suscripcion);

        billetera.bloquear(tenantId);
        BigDecimal deBilletera = billetera.saldo(tenantId).max(BigDecimal.ZERO).min(precio);
        BigDecimal aCobrar = precio.subtract(deBilletera);

        if (aCobrar.signum() > 0 && wompi.configurado()) {
            return conEnlace(suscripcion, aCobrar, deBilletera, concepto);
        }

        ResultadoCobro cobro = aCobrar.signum() > 0
                ? procesadorPago.cobrar(aCobrar, concepto)
                : new ResultadoCobro(true, null, "Cubierto con el saldo de su billetera");

        Pago pago = pagoRepository.save(Pago.builder()
                .tenant(suscripcion.getTenant())
                .suscripcion(suscripcion)
                .monto(aCobrar)
                .cubiertoBilletera(cobro.exitoso() ? deBilletera : BigDecimal.ZERO)
                .metodo(aCobrar.signum() > 0 ? procesadorPago.nombre() : METODO_BILLETERA)
                .estado(cobro.exitoso() ? EstadoPago.EXITOSO : EstadoPago.FALLIDO)
                .referenciaPasarela(cobro.referencia())
                .build());

        if (cobro.exitoso()) {
            aplicarBilletera(pago, deBilletera, suscripcion);
        }
        return new Resultado(pago, cobro);
    }

    /** Descuenta el saldo usado y premia a quien invito a esta clinica. */
    void aplicarBilletera(Pago pago, BigDecimal deBilletera, Suscripcion suscripcion) {
        UUID tenantId = suscripcion.getTenant().getId();
        if (deBilletera.signum() > 0) {
            billetera.descontar(tenantId, deBilletera, "Aplicado a su mensualidad del plan " + suscripcion.getPlan().getNombre(), pago.getId());
        }
        billetera.acreditarReferido(tenantId, pago.getId());
    }

    private Resultado conEnlace(Suscripcion suscripcion, BigDecimal aCobrar, BigDecimal deBilletera, String concepto) {
        Instant limite = Instant.now().minus(DIAS_ENLACE, ChronoUnit.DAYS);
        var abierto = pagoRepository.findFirstBySuscripcionIdAndEstadoOrderByCreadoEnDesc(suscripcion.getId(), EstadoPago.PENDIENTE)
                .filter(p -> p.getEnlaceUrl() != null && p.getCreadoEn().isAfter(limite))
                .filter(p -> p.getMonto().compareTo(aCobrar) == 0 && p.getCubiertoBilletera().compareTo(deBilletera) == 0);
        if (abierto.isPresent()) {
            return new Resultado(abierto.get(), new ResultadoCobro(false, null, null));
        }

        Pago pago = pagoRepository.save(Pago.builder()
                .tenant(suscripcion.getTenant())
                .suscripcion(suscripcion)
                .monto(aCobrar)
                .cubiertoBilletera(deBilletera)
                .metodo(METODO_WOMPI)
                .estado(EstadoPago.PENDIENTE)
                .build());
        try {
            WompiCliente.Enlace enlace = wompi.crearEnlace(pago.getId().toString(), aCobrar, concepto,
                    urlFrontend + "/pago-wompi", urlPublica + "/api/v1/pagos/wompi/webhook");
            pago.setEnlaceId(enlace.id());
            pago.setEnlaceUrl(enlace.url());
            return new Resultado(pagoRepository.save(pago), new ResultadoCobro(false, null, null));
        } catch (RuntimeException e) {
            log.error("No se pudo crear el enlace de Wompi para el pago {}", pago.getId(), e);
            pago.setEstado(EstadoPago.FALLIDO);
            pago.setCubiertoBilletera(BigDecimal.ZERO);
            return new Resultado(pagoRepository.save(pago), new ResultadoCobro(false, null,
                    "No pudimos conectar con Wompi para generar su pago. Intente de nuevo en unos minutos."));
        }
    }
}
