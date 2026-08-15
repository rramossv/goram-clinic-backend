package com.goram.clinic.suscripcion;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.PagoResponse;
import com.goram.clinic.pago.ProcesadorPago;
import com.goram.clinic.pago.ResultadoCobro;
import com.goram.clinic.tenancy.TenantContext;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SuscripcionService {

    private static final int DIAS_CICLO_FACTURACION = 30;

    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final ProcesadorPago procesadorPago;

    @Transactional(readOnly = true)
    public SuscripcionResponse obtenerActual() {
        return suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .map(SuscripcionResponse::from)
                .orElseThrow(() -> new NotFoundException("No hay suscripcion para esta clinica"));
    }

    @Transactional
    public PagoResponse pagar() {
        Suscripcion suscripcion = suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .orElseThrow(() -> new NotFoundException("No hay suscripcion para esta clinica"));

        if (suscripcion.getEstado() == EstadoSuscripcion.CANCELADA) {
            throw new ConflictException("La suscripcion esta cancelada");
        }

        ResultadoCobro resultado = procesadorPago.cobrar(
                suscripcion.getPlan().getPrecioMensual(),
                "Suscripcion GoRam Clinic - " + suscripcion.getPlan().getNombre());

        Pago pago = pagoRepository.save(Pago.builder()
                .tenant(suscripcion.getTenant())
                .suscripcion(suscripcion)
                .monto(suscripcion.getPlan().getPrecioMensual())
                .metodo(procesadorPago.nombre())
                .estado(resultado.exitoso() ? EstadoPago.EXITOSO : EstadoPago.FALLIDO)
                .referenciaPasarela(resultado.referencia())
                .build());

        if (resultado.exitoso()) {
            suscripcion.setEstado(EstadoSuscripcion.ACTIVA);
            suscripcion.setProximaFechaCobro(Instant.now().plus(DIAS_CICLO_FACTURACION, ChronoUnit.DAYS));
            suscripcionRepository.save(suscripcion);
        }

        return PagoResponse.from(pago);
    }
}
