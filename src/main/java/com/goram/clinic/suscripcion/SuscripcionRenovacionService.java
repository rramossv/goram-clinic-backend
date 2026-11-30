package com.goram.clinic.suscripcion;

import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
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
    static final int DIAS_ESPERA_COBRO_AUTOMATICO = 2;

    private final SuscripcionRepository suscripcionRepository;
    private final CobroSuscripcion cobro;
    private final AccesoSuscripcion acceso;
    private final UsuarioRepository usuarioRepository;
    private final EmailSender emailSender;
    private final CobroAutomatico cobroAutomatico;

    @Value("${frontend.url:http://localhost:5173}")
    private String urlFrontend;

    private void avisarEnlace(Suscripcion s, Pago pago) {
        String limite = DateTimeFormatter.ofPattern("d 'de' MMMM", new Locale("es", "SV"))
                .withZone(ZoneId.of("America/El_Salvador")).format(AccesoSuscripcion.finGracia(s));
        String cuerpo = """
                <p>Buen día,</p>
                <p>Su mensualidad de GoRam Clinic (plan %s) está lista para pagar: <b>$%s</b>%s.</p>
                <p><a href="%s">Pagar con tarjeta en Wompi</a></p>
                <p>Puede seguir usando el sistema con normalidad hasta el %s. También puede pagar desde Suscripción, en %s.</p>
                <p>Gracias por confiar en GoRam Clinic.</p>
                """.formatted(s.getPlan().getNombre(), pago.getMonto().toPlainString(),
                pago.getCubiertoBilletera().signum() > 0 ? " (ya descontamos $" + pago.getCubiertoBilletera().toPlainString() + " de su saldo de referidos)" : "",
                pago.getEnlaceUrl(), limite, urlFrontend);
        for (Usuario admin : usuarioRepository.findByTenant_IdAndRolAndActivoTrue(s.getTenant().getId(), Rol.ADMIN_CLINICA)) {
            try {
                emailSender.enviar(admin.getEmail(), "Su mensualidad de GoRam Clinic", cuerpo);
            } catch (RuntimeException e) {
                log.error("No se pudo enviar el enlace de pago a {}", admin.getEmail(), e);
            }
        }
    }

    @Transactional
    public void renovarActivasVencidas() {
        Instant ahora = Instant.now();
        List<Suscripcion> vencidas = suscripcionRepository
                .findByEstadoAndProximaFechaCobroLessThanEqual(EstadoSuscripcion.ACTIVA, ahora);

        for (Suscripcion suscripcion : vencidas) {
            // con cobro automatico Wompi cobra ese dia: se le da tiempo antes de pedir el pago a mano
            if (cobroAutomatico.afiliado(suscripcion)
                    && suscripcion.getProximaFechaCobro().isAfter(ahora.minus(DIAS_ESPERA_COBRO_AUTOMATICO, ChronoUnit.DAYS))) {
                continue;
            }
            CobroSuscripcion.Resultado resultado = cobro.cobrar(suscripcion,
                    "Renovacion GoRam Clinic - " + suscripcion.getPlan().getNombre());

            if (resultado.exitoso()) {
                suscripcion.setProximaFechaCobro(ahora.plus(DIAS_CICLO_FACTURACION, ChronoUnit.DAYS));
            } else {
                suscripcion.setEstado(EstadoSuscripcion.PENDIENTE_PAGO);
                if (resultado.pendiente()) {
                    // Wompi: la clinica paga con su enlace durante los dias de gracia
                    avisarEnlace(suscripcion, resultado.pago());
                } else {
                    log.warn("Renovacion fallida para suscripcion {}: pago {}", suscripcion.getId(), resultado.pago().getId());
                }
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
