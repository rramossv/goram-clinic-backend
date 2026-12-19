package com.goram.clinic.suscripcion;

import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

/**
 * Prueba gratis de 7 dias sin tarjeta (campana de anuncios). El dia del
 * registro es el dia 1 y la prueba termina al acabar el dia 7, en la zona de
 * la clinica. Al vencer, el sistema pide pagar el primer mes por el flujo de
 * siempre (pago en Wompi y despues guardar la tarjeta). Nunca se borra nada.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PruebaGratis {

    public static final int DIAS = 7;
    /** dias de prueba en que se manda el correo de "le quedan X dias" */
    private static final List<Integer> DIAS_AVISO = List.of(5, 6);

    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EmailSender emailSender;
    private final EntityManager em;

    @Value("${frontend.url:http://localhost:5173}")
    private String urlFrontend;

    /** Fin del dia 7 contando el dia del registro como dia 1. */
    public static Instant finDePrueba(String zonaHoraria, Instant registro) {
        ZoneId zona = ZoneId.of(zonaHoraria);
        return LocalDate.ofInstant(registro, zona).plusDays(DIAS).atStartOfDay(zona).toInstant();
    }

    /** Lo que la clinica ya hizo en el sistema: se usa en los correos, el bloqueo y el panel de GoRam. */
    public record Uso(long citas, long pacientes, long recetas) {
    }

    public record Resumen(Instant pruebaHasta, int dia, int diasRestantes, boolean vencida,
                          long citas, long pacientes, long recetas, String nombreAdmin, BigDecimal precioMensual) {
    }

    public Uso uso(UUID tenantId) {
        return new Uso(
                contar("select count(*) from citas where tenant_id = :t", tenantId),
                contar("select count(*) from pacientes where tenant_id = :t", tenantId),
                contar("""
                        select count(*) from consultas where tenant_id = :t
                          and (jsonb_array_length(receta_items) > 0 or coalesce(trim(receta), '') <> '')""", tenantId));
    }

    private long contar(String sql, UUID tenantId) {
        return ((Number) em.createNativeQuery(sql).setParameter("t", tenantId).getSingleResult()).longValue();
    }

    /** Dia de prueba (1 a 7) y dias que quedan contando hoy, en la zona de la clinica. */
    static int dia(Suscripcion s, Instant ahora) {
        ZoneId zona = ZoneId.of(s.getTenant().getZonaHoraria());
        LocalDate fin = LocalDate.ofInstant(s.getPruebaHasta(), zona);
        LocalDate hoy = LocalDate.ofInstant(ahora, zona);
        return (int) (DIAS - ChronoUnit.DAYS.between(hoy, fin) + 1);
    }

    @Transactional(readOnly = true)
    public Resumen resumen() {
        UUID tenantId = TenantContext.getTenantId();
        Suscripcion s = suscripcionRepository.findByTenantId(tenantId)
                .filter(x -> x.getPruebaHasta() != null)
                .orElseThrow(() -> new NotFoundException("Esta clínica no tiene prueba gratis"));
        Instant ahora = Instant.now();
        int dia = Math.max(1, Math.min(DIAS + 1, dia(s, ahora)));
        Uso u = uso(tenantId);
        String admin = usuarioRepository.findByTenant_IdAndRolAndActivoTrue(tenantId, Rol.ADMIN_CLINICA).stream()
                .findFirst().map(Usuario::getNombre).orElse(null);
        return new Resumen(s.getPruebaHasta(), Math.min(dia, DIAS), Math.max(0, DIAS - dia + 1), !ahora.isBefore(s.getPruebaHasta()),
                u.citas(), u.pacientes(), u.recetas(), admin, CobroSuscripcion.precio(s));
    }

    /** Correo de los dias 5 y 6. Lo llama PruebaGratisJob con el bypass de RLS. */
    @Transactional
    public void avisar() {
        Instant ahora = Instant.now();
        for (Suscripcion s : suscripcionRepository.findByEstadoAndPruebaHastaAfter(EstadoSuscripcion.PENDIENTE_PAGO, ahora)) {
            if (pagoRepository.existsBySuscripcionIdAndEstado(s.getId(), EstadoPago.EXITOSO)) {
                continue;
            }
            int dia = dia(s, ahora);
            if (!DIAS_AVISO.contains(dia) || (s.getPruebaUltimoAviso() != null && s.getPruebaUltimoAviso() >= dia)) {
                continue;
            }
            Tenant t = s.getTenant();
            Uso u = uso(t.getId());
            int quedan = DIAS - dia + 1;
            for (Usuario admin : usuarioRepository.findByTenant_IdAndRolAndActivoTrue(t.getId(), Rol.ADMIN_CLINICA)) {
                try {
                    emailSender.enviar(admin.getEmail(), "Le quedan " + quedan + " días de prueba en GoRam Clinic",
                            correo(admin.getNombre(), quedan, u, CobroSuscripcion.precio(s)));
                } catch (RuntimeException e) {
                    log.error("No se pudo enviar el aviso de prueba a {}", admin.getEmail(), e);
                }
            }
            s.setPruebaUltimoAviso(dia);
            suscripcionRepository.save(s);
            log.info("Aviso de prueba dia {} enviado a la clinica {}", dia, t.getId());
        }
    }

    private String correo(String nombre, int quedan, Uso u, BigDecimal precio) {
        String uso = u.citas() + u.pacientes() + u.recetas() == 0
                ? "<p>Todavía no ha registrado pacientes. Pruebe hoy: registre a su próximo paciente y agéndele una cita; toma menos de un minuto.</p>"
                : "<p>En estos días ya lleva:</p><ul>"
                        + "<li><b>" + u.citas() + "</b> " + (u.citas() == 1 ? "cita agendada" : "citas agendadas") + "</li>"
                        + "<li><b>" + u.pacientes() + "</b> " + (u.pacientes() == 1 ? "expediente creado" : "expedientes creados") + "</li>"
                        + "<li><b>" + u.recetas() + "</b> " + (u.recetas() == 1 ? "receta con QR" : "recetas con QR") + "</li></ul>"
                        + "<p>Todo eso se queda guardado.</p>";
        return """
                <p>Buen día%s,</p>
                <p>Le %s <b>%d %s</b> de prueba gratis en GoRam Clinic.</p>
                %s
                <p>Para seguir sin interrupciones, active su plan por <b>$%s al mes</b>. Sin contratos; puede cancelar cuando quiera.</p>
                <p><a href="%s/activar" style="display:inline-block;background:#076961;color:#ffffff;padding:12px 22px;border-radius:8px;text-decoration:none;font-weight:600">Activar mi plan</a></p>
                <p>¿Dudas? Responda este correo y le ayudamos.</p>
                <p>Equipo GoRam Clinic</p>
                """.formatted(nombre == null ? "" : ", " + HtmlUtils.htmlEscape(nombre), quedan == 1 ? "queda" : "quedan", quedan,
                quedan == 1 ? "día" : "días", uso, precio.stripTrailingZeros().toPlainString(), urlFrontend);
    }
}
