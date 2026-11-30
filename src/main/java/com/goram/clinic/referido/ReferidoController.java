package com.goram.clinic.referido;

import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ReferidoController {

    private final BilleteraService billetera;
    private final TenantRepository tenantRepository;
    private final SuscripcionRepository suscripcionRepository;

    /**
     * proximoCobroTarjeta: lo que se cobrara a la tarjeta en la siguiente
     * mensualidad, ya descontado el saldo.
     */
    public record Billetera(String codigo, BigDecimal premioPorInvitada, BigDecimal saldo, BigDecimal precioPlan,
                            BigDecimal proximoCobroTarjeta, List<BilleteraService.Invitada> invitadas,
                            List<BilleteraService.Movimiento> movimientos) {
    }

    public record Invitacion(String clinica) {
    }

    // bajo /suscripciones para que se vea aun con la mensualidad pendiente
    @GetMapping("/api/v1/suscripciones/billetera")
    @Transactional(readOnly = true)
    public Billetera billetera(@AuthenticationPrincipal JwtPrincipal principal) {
        if (!"ADMIN_CLINICA".equals(principal.rol())) {
            throw new ForbiddenException("Solo el administrador de la clínica puede ver la billetera");
        }
        UUID tenantId = TenantContext.getTenantId();
        Tenant tenant = tenantRepository.findById(tenantId).orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
        BigDecimal saldo = billetera.saldo(tenantId);
        BigDecimal precio = suscripcionRepository.findByTenantId(tenantId)
                .map(com.goram.clinic.suscripcion.CobroSuscripcion::precio).orElse(BigDecimal.ZERO);
        BigDecimal aTarjeta = precio.subtract(saldo.max(BigDecimal.ZERO).min(precio));
        return new Billetera(tenant.getCodigoReferido(), tenant.getPremioReferido(), saldo, precio, aTarjeta,
                billetera.invitadas(tenantId), billetera.movimientos(tenantId));
    }

    /** Para el formulario de registro: "Le invitó ...". Solo expone el nombre. */
    @GetMapping("/api/v1/publico/invitacion/{codigo}")
    @Transactional(readOnly = true)
    public Invitacion invitacion(@PathVariable String codigo) {
        return tenantRepository.findByCodigoReferido(codigo.trim().toUpperCase(Locale.ROOT))
                .map(t -> new Invitacion(t.getNombre()))
                .orElseThrow(() -> new NotFoundException("Enlace de invitación no válido"));
    }
}
