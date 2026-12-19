package com.goram.clinic.suscripcion;

import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.wompi.WompiCliente;
import com.goram.clinic.referido.BilleteraService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Completa un pago PENDIENTE de Wompi. Llega por dos caminos (el webhook y
 * el regreso del cliente a /pago-wompi), los dos firmados con el API Secret;
 * aun asi la transaccion se pregunta directo a Wompi antes de activar nada:
 * aprobada, real (salvo modo pruebas), por el monto exacto y no usada antes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ConfirmacionPago {

    private static final int DIAS_CICLO_FACTURACION = 30;

    public enum Estado { CONFIRMADO, PENDIENTE, RECHAZADO }

    public record Resultado(Estado estado, String mensaje) {
    }

    private final PagoRepository pagoRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final CobroSuscripcion cobro;
    private final BilleteraService billetera;
    private final WompiCliente wompi;
    private final AccesoSuscripcion acceso;
    private final com.goram.clinic.meta.MetaConversionsService meta;

    @Value("${wompi.aceptar-pruebas:false}")
    private boolean aceptarPruebas;

    /**
     * Los parametros con que Wompi regresa al cliente vienen firmados:
     * HMAC(identificadorEnlaceComercio + idTransaccion + idEnlace + monto).
     */
    public boolean regresoValido(Map<String, String> p) {
        String datos = p.getOrDefault("identificadorEnlaceComercio", "") + p.getOrDefault("idTransaccion", "")
                + p.getOrDefault("idEnlace", "") + p.getOrDefault("monto", "");
        return wompi.firmaValida(datos, p.get("hash"));
    }

    @Transactional
    public Resultado confirmar(String referencia, String idTransaccion) {
        UUID pagoId;
        try {
            pagoId = UUID.fromString(referencia == null ? "" : referencia.trim());
        } catch (IllegalArgumentException e) {
            return new Resultado(Estado.RECHAZADO, "No encontramos ese pago.");
        }
        Pago pago = pagoRepository.bloquear(pagoId).orElse(null);
        if (pago == null || !CobroSuscripcion.METODO_WOMPI.equals(pago.getMetodo())) {
            return new Resultado(Estado.RECHAZADO, "No encontramos ese pago.");
        }
        if (pago.getEstado() == EstadoPago.EXITOSO) {
            return new Resultado(Estado.CONFIRMADO, null);
        }
        if (idTransaccion == null || idTransaccion.isBlank()) {
            return new Resultado(Estado.PENDIENTE, null);
        }
        if (pagoRepository.existsByMetodoAndEstadoAndReferenciaPasarela(CobroSuscripcion.METODO_WOMPI, EstadoPago.EXITOSO, idTransaccion)) {
            log.warn("Transaccion Wompi {} ya confirmo otro pago; se ignora para {}", idTransaccion, pagoId);
            return new Resultado(Estado.RECHAZADO, "Esa transacción ya se aplicó a otro pago.");
        }

        WompiCliente.Transaccion t;
        try {
            t = wompi.consultar(idTransaccion);
        } catch (RuntimeException e) {
            log.error("No se pudo consultar la transaccion Wompi {}", idTransaccion, e);
            return new Resultado(Estado.PENDIENTE, "Estamos confirmando su pago con Wompi. Puede tardar unos minutos.");
        }
        if (!t.aprobada()) {
            return new Resultado(Estado.RECHAZADO, "Su banco no aprobó el pago. Puede intentarlo de nuevo con otra tarjeta.");
        }
        if (!t.real() && !aceptarPruebas) {
            log.warn("Transaccion de prueba {} rechazada (wompi.aceptar-pruebas=false)", idTransaccion);
            return new Resultado(Estado.RECHAZADO, "El pago se hizo en modo de pruebas y no se aplicó.");
        }
        if (t.monto() == null || t.monto().compareTo(pago.getMonto()) != 0) {
            log.error("Monto distinto en transaccion {}: Wompi {} vs pago {} ({})", idTransaccion, t.monto(), pago.getMonto(), pagoId);
            return new Resultado(Estado.RECHAZADO, "El monto pagado no coincide. Escríbanos a soporte@goramsv.com.");
        }

        Suscripcion s = pago.getSuscripcion();
        UUID tenantId = s.getTenant().getId();
        boolean pagoAntes = pagoRepository.existsBySuscripcionIdAndEstado(s.getId(), EstadoPago.EXITOSO);

        // el saldo pudo cambiar desde que se creo el enlace: se usa lo que haya
        billetera.bloquear(tenantId);
        BigDecimal deBilletera = pago.getCubiertoBilletera().min(billetera.saldo(tenantId).max(BigDecimal.ZERO));
        pago.setCubiertoBilletera(deBilletera);
        pago.setEstado(EstadoPago.EXITOSO);
        pago.setReferenciaPasarela(idTransaccion);
        pago.setConfirmadoEn(Instant.now());
        pagoRepository.saveAndFlush(pago);
        cobro.aplicarBilletera(pago, deBilletera, s);

        // al dia o dentro de la gracia: el ciclo sigue desde su fecha; si no, desde hoy
        Instant ahora = Instant.now();
        boolean continua = pagoAntes && s.getEstado() != EstadoSuscripcion.SUSPENDIDA
                && AccesoSuscripcion.finGracia(s).isAfter(ahora);
        // quien paga durante su prueba gratis no pierde los dias que le quedaban
        boolean dentroDePrueba = !pagoAntes && s.getPruebaHasta() != null && s.getPruebaHasta().isAfter(ahora);
        Instant desde = continua ? s.getProximaFechaCobro() : dentroDePrueba ? s.getPruebaHasta() : ahora;
        s.setProximaFechaCobro(desde.plus(DIAS_CICLO_FACTURACION, ChronoUnit.DAYS));
        s.setEstado(EstadoSuscripcion.ACTIVA);
        suscripcionRepository.save(s);
        acceso.olvidar(tenantId);
        if (!pagoAntes) {
            // primer pago de la clinica (no las mensualidades): compra para Meta, una vez guardado
            BigDecimal monto = pago.getMonto();
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            meta.primerPago(tenantId, idTransaccion, monto);
                        }
                    });
        }
        log.info("Pago {} confirmado por Wompi (transaccion {}, ${})", pagoId, idTransaccion, pago.getMonto());
        return new Resultado(Estado.CONFIRMADO, null);
    }
}
