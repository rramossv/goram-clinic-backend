package com.goram.clinic.suscripcion;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.wompi.WompiCliente;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.usuario.Rol;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobro automatico mensual con el enlace recurrente de Wompi: es la forma
 * normal de pagar. El enlace recurrente de Wompi NO cobra al afiliar la
 * tarjeta, solo el dia de pago (verificado 2026-12-09: tarjeta afiliada a las
 * 20:17 del dia de pago, 0 cargos). Por eso el primer mes se paga con un
 * enlace normal (cobro inmediato) y la tarjeta se afilia despues, ya al dia,
 * con el dia de cobro del mes siguiente. Cada clinica tiene su propio enlace, por su monto y su dia
 * de cobro; pone su tarjeta una vez en Wompi y Wompi le cobra cada mes hasta
 * que lo cancele. Mientras no entre el primer cobro, la clinica sigue
 * bloqueada como cualquier clinica sin pagar. Cada cargo que
 * Wompi avisa se confirma preguntandole a Wompi (aprobado, real, monto
 * exacto, no usado antes) antes de renovar el mes.
 *
 * Si cambia el monto (plan o precio especial) el enlace viejo se desactiva:
 * seguiria cobrando lo anterior. La clinica lo vuelve a activar.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CobroAutomatico {

    static final ZoneId ZONA = ZoneId.of("America/El_Salvador");
    /** Wompi acepta cualquier dia, pero el 29-31 no existe todos los meses. */
    private static final int DIA_MAXIMO = 28;

    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final WompiCliente wompi;
    private final CobroSuscripcion cobro;
    private final AccesoSuscripcion acceso;

    @Value("${wompi.aceptar-pruebas:false}")
    private boolean aceptarPruebas;

    /**
     * disponible: Wompi esta conectado. activo: hay enlace creado. afiliado:
     * ya hay una tarjeta afiliada en Wompi. desactualizado: el monto del
     * enlace ya no es la mensualidad actual (no deberia pasar; se desactiva).
     * requerido: la clinica pago su mes pero aun no guarda su tarjeta; no entra
     * al sistema hasta guardarla (no aplica a precios pactados con GoRam ni a
     * cuentas pagadas por adelantado mas de un mes).
     */
    public record Estado(boolean disponible, boolean activo, boolean afiliado, String url,
                         BigDecimal monto, Integer dia, BigDecimal mensualidad, boolean requerido) {
    }

    @Transactional
    public Estado estado() {
        Suscripcion s = actual();
        afiliado(s);
        return estadoDe(s);
    }

    @Transactional
    public Estado activar(String rol) {
        soloAdmin(rol);
        if (!wompi.configurado()) {
            throw new ConflictException("El cobro automático no está disponible por ahora.");
        }
        Suscripcion s = actual();
        if (s.getEstado() == EstadoSuscripcion.CANCELADA) {
            throw new ConflictException("La suscripción está cancelada");
        }
        // sin el mes pagado, Wompi no cobraria hasta el proximo dia de pago
        if (s.getEstado() != EstadoSuscripcion.ACTIVA || !s.getProximaFechaCobro().isAfter(Instant.now())) {
            throw new ConflictException("Primero pague su mensualidad; después guarda su tarjeta para los meses siguientes.");
        }
        BigDecimal monto = CobroSuscripcion.precio(s);
        if (monto.signum() <= 0) {
            throw new ConflictException("Su mensualidad es de $0: no necesita tarjeta.");
        }
        int dia = diaDeCobro(s);
        if (s.getRecurrenteId() != null) {
            if (monto.compareTo(s.getRecurrenteMonto()) == 0 && dia == s.getRecurrenteDia()) {
                return estadoDe(s);
            }
            quitar(s);
        }

        String clinica = s.getTenant().getNombre();
        String plan = s.getPlan().getNombre();
        WompiCliente.Enlace enlace;
        try {
            enlace = wompi.crearRecurrente(
                    recortar("GoRam Clinic " + plan + " - " + clinica, 100),
                    monto, dia,
                    recortar("Mensualidad de GoRam Clinic, plan " + plan + ", para " + clinica
                            + ". Se cobra el día " + dia + " de cada mes.", 250));
        } catch (RuntimeException e) {
            log.error("No se pudo crear el enlace recurrente de Wompi para la suscripcion {}", s.getId(), e);
            throw new ConflictException("No pudimos conectar con Wompi. Intente de nuevo en unos minutos.");
        }
        s.setRecurrenteId(enlace.id());
        s.setRecurrenteUrl(enlace.url());
        s.setRecurrenteMonto(monto);
        s.setRecurrenteDia(dia);
        s.setRecurrenteAfiliadoEn(null);
        suscripcionRepository.save(s);
        log.info("Cobro automatico creado para suscripcion {}: ${} el dia {} (enlace {})", s.getId(), monto, dia, enlace.id());
        return estadoDe(s);
    }

    @Transactional
    public Estado desactivar(String rol) {
        soloAdmin(rol);
        Suscripcion s = actual();
        quitar(s);
        suscripcionRepository.save(s);
        return estadoDe(s);
    }

    /**
     * Desactiva el enlace en Wompi y lo olvida. Si Wompi no responde, falla:
     * olvidarlo sin desactivarlo dejaria a Wompi cobrando sin que se aplique.
     */
    public void quitar(Suscripcion s) {
        String id = s.getRecurrenteId();
        if (id == null) {
            return;
        }
        try {
            // el POST de Wompi alterna el estado: si quedo activo, estaba inactivo
            if (wompi.desactivarRecurrente(id) && wompi.desactivarRecurrente(id)) {
                throw new IllegalStateException("Wompi sigue mostrando activo el enlace " + id);
            }
        } catch (RuntimeException e) {
            log.error("No se pudo desactivar el enlace recurrente {} de la suscripcion {}", id, s.getId(), e);
            throw new ConflictException("No pudimos pausar el cobro automático en Wompi. Intente de nuevo en unos minutos.");
        }
        s.setRecurrenteId(null);
        s.setRecurrenteUrl(null);
        s.setRecurrenteMonto(null);
        s.setRecurrenteDia(null);
        s.setRecurrenteAfiliadoEn(null);
        log.info("Cobro automatico desactivado para suscripcion {} (enlace {})", s.getId(), id);
    }

    /** ¿Ya hay una tarjeta afiliada? Se pregunta a Wompi hasta verla una vez. */
    boolean afiliado(Suscripcion s) {
        if (s.getRecurrenteId() == null) {
            return false;
        }
        if (s.getRecurrenteAfiliadoEn() == null && wompi.configurado()) {
            try {
                if (wompi.suscritosRecurrente(s.getRecurrenteId()) > 0) {
                    s.setRecurrenteAfiliadoEn(Instant.now());
                    suscripcionRepository.save(s);
                }
            } catch (RuntimeException e) {
                log.warn("No se pudo consultar los suscritos del enlace {}: {}", s.getRecurrenteId(), e.getMessage());
            }
        }
        return s.getRecurrenteAfiliadoEn() != null;
    }

    public boolean esEnlaceRecurrente(String enlaceId) {
        return enlaceId != null && !enlaceId.isBlank() && suscripcionRepository.findByRecurrenteId(enlaceId).isPresent();
    }

    /** Un cargo mensual que Wompi avisa por el webhook (corre como sistema). */
    @Transactional
    public ConfirmacionPago.Resultado confirmarCargo(String enlaceId, String idTransaccion) {
        Suscripcion encontrada = suscripcionRepository.findByRecurrenteId(enlaceId).orElse(null);
        if (encontrada == null) {
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.RECHAZADO, "No encontramos ese cobro automático.");
        }
        Suscripcion s = suscripcionRepository.bloquear(encontrada.getId()).orElseThrow();
        if (idTransaccion == null || idTransaccion.isBlank()) {
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.PENDIENTE, null);
        }
        if (pagoRepository.existsByMetodoAndEstadoAndReferenciaPasarela(CobroSuscripcion.METODO_WOMPI, EstadoPago.EXITOSO, idTransaccion)) {
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.CONFIRMADO, null);
        }

        WompiCliente.Transaccion t;
        try {
            t = wompi.consultar(idTransaccion);
        } catch (RuntimeException e) {
            log.error("No se pudo consultar la transaccion recurrente {}", idTransaccion, e);
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.PENDIENTE, null);
        }
        if (!t.aprobada()) {
            log.warn("Cargo automatico {} de la suscripcion {} no aprobado", idTransaccion, s.getId());
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.RECHAZADO, null);
        }
        if (!t.real() && !aceptarPruebas) {
            log.warn("Cargo automatico de prueba {} rechazado (wompi.aceptar-pruebas=false)", idTransaccion);
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.RECHAZADO, null);
        }
        if (t.monto() == null || s.getRecurrenteMonto() == null || t.monto().compareTo(s.getRecurrenteMonto()) != 0) {
            log.error("Monto distinto en cargo automatico {}: Wompi {} vs enlace {} (suscripcion {})",
                    idTransaccion, t.monto(), s.getRecurrenteMonto(), s.getId());
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.RECHAZADO, null);
        }

        boolean pagoAntes = pagoRepository.existsBySuscripcionIdAndEstado(s.getId(), EstadoPago.EXITOSO);
        Instant ahora = Instant.now();
        Pago pago = pagoRepository.saveAndFlush(Pago.builder()
                .tenant(s.getTenant())
                .suscripcion(s)
                .monto(t.monto())
                .metodo(CobroSuscripcion.METODO_WOMPI)
                .estado(EstadoPago.EXITOSO)
                .referenciaPasarela(idTransaccion)
                .enlaceId(enlaceId)
                .confirmadoEn(ahora)
                .build());
        // el saldo de referidos no se descuenta (Wompi cobra el monto fijo), pero si se premia a quien invito
        cobro.aplicarBilletera(pago, BigDecimal.ZERO, s);

        // meses de calendario para seguir alineado con el dia de cobro de Wompi
        boolean continua = pagoAntes && s.getEstado() != EstadoSuscripcion.SUSPENDIDA
                && AccesoSuscripcion.finGracia(s).isAfter(ahora);
        Instant desde = continua ? s.getProximaFechaCobro() : ahora;
        s.setProximaFechaCobro(desde.atZone(ZONA).plusMonths(1).toInstant());
        s.setEstado(EstadoSuscripcion.ACTIVA);
        if (s.getRecurrenteAfiliadoEn() == null) {
            s.setRecurrenteAfiliadoEn(ahora);
        }
        suscripcionRepository.save(s);
        acceso.olvidar(s.getTenant().getId());
        log.info("Cargo automatico {} confirmado por Wompi para suscripcion {} (${})", idTransaccion, s.getId(), t.monto());
        return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.CONFIRMADO, null);
    }

    /**
     * Al dia: el dia en que vence lo ya pagado. Sin pagar (recien registrada,
     * vencida o suspendida): hoy, para que el primer cobro sea lo antes posible.
     */
    static int diaDeCobro(Suscripcion s) {
        Instant ahora = Instant.now();
        boolean alDia = s.getEstado() == EstadoSuscripcion.ACTIVA && s.getProximaFechaCobro().isAfter(ahora);
        Instant base = alDia ? s.getProximaFechaCobro() : ahora;
        return Math.min(base.atZone(ZONA).getDayOfMonth(), DIA_MAXIMO);
    }

    private Estado estadoDe(Suscripcion s) {
        boolean activo = s.getRecurrenteId() != null;
        boolean disponible = wompi.configurado() && CobroSuscripcion.precio(s).signum() > 0;
        boolean afiliado = s.getRecurrenteAfiliadoEn() != null;
        boolean requerido = disponible && !afiliado
                && s.getEstado() == EstadoSuscripcion.ACTIVA
                && s.getTenant().getPrecioEspecial() == null
                && s.getProximaFechaCobro().isAfter(Instant.now())
                && s.getProximaFechaCobro().isBefore(Instant.now().plus(java.time.Duration.ofDays(40)));
        return new Estado(disponible, activo, afiliado,
                activo ? s.getRecurrenteUrl() : null, s.getRecurrenteMonto(),
                activo ? s.getRecurrenteDia() : diaDeCobro(s), CobroSuscripcion.precio(s), requerido);
    }

    private Suscripcion actual() {
        return suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .orElseThrow(() -> new NotFoundException("No hay suscripción para esta clínica"));
    }

    private static void soloAdmin(String rol) {
        if (!Rol.ADMIN_CLINICA.name().equals(rol)) {
            throw new ForbiddenException("Solo un administrador puede cambiar el cobro automático");
        }
    }

    private static String recortar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
