package com.goram.clinic.suscripcion;

import com.goram.clinic.tenant.Tenant;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Separado de SuscripcionRenovacionJob a proposito: @Transactional aqui solo
// funciona si se invoca desde OTRO bean (el Job), nunca por auto-invocacion
// dentro de la misma clase -- y ademas se necesita la transaccion abierta
// durante todo el metodo para poder leer suscripcion.getPlan()/getTenant()
// (proxies lazy) sin LazyInitializationException.
@Service
@RequiredArgsConstructor
@Slf4j
public class SuscripcionRenovacionService {

    private static final int DIAS_CICLO_FACTURACION = 30;

    private final SuscripcionRepository suscripcionRepository;
    private final CobroSuscripcion cobro;
    private final AccesoSuscripcion acceso;

    @Transactional
    public void renovarActivasVencidas() {
        Instant ahora = Instant.now();
        List<Suscripcion> vencidas = suscripcionRepository
                .findByEstadoAndProximaFechaCobroLessThanEqual(EstadoSuscripcion.ACTIVA, ahora);

        for (Suscripcion suscripcion : vencidas) {
            CobroSuscripcion.Resultado resultado = cobro.cobrar(suscripcion,
                    "Renovacion GoRam Clinic - " + suscripcion.getPlan().getNombre());

            if (resultado.exitoso()) {
                suscripcion.setProximaFechaCobro(ahora.plus(DIAS_CICLO_FACTURACION, ChronoUnit.DAYS));
            } else {
                suscripcion.setEstado(EstadoSuscripcion.PENDIENTE_PAGO);
                log.warn("Renovacion fallida para suscripcion {}: pago {}", suscripcion.getId(), resultado.pago().getId());
            }
            suscripcionRepository.save(suscripcion);
            acceso.olvidar(suscripcion.getTenant().getId());
        }
    }

    @Transactional
    public void suspenderPendientesVencidas() {
        Instant limiteGracia = Instant.now().minus(AccesoSuscripcion.DIAS_GRACIA, ChronoUnit.DAYS);
        List<Suscripcion> pendientesVencidas = suscripcionRepository
                .findByEstadoAndProximaFechaCobroLessThanEqual(EstadoSuscripcion.PENDIENTE_PAGO, limiteGracia);

        for (Suscripcion suscripcion : pendientesVencidas) {
            suscripcion.setEstado(EstadoSuscripcion.SUSPENDIDA);
            suscripcionRepository.save(suscripcion);
            // no se suspende el tenant: la clinica debe poder ingresar para pagar
            // y reactivarse; AccesoSuscripcion bloquea todo lo demas
            Tenant tenant = suscripcion.getTenant();
            acceso.olvidar(tenant.getId());

            log.warn("Clinica {} suspendida por falta de pago (suscripcion {})", tenant.getId(), suscripcion.getId());
        }
    }
}
