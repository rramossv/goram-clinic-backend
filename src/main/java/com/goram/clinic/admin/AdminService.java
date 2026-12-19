package com.goram.clinic.admin;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.demo.DemoSeedService;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.referido.BilleteraService;
import com.goram.clinic.suscripcion.AccesoSuscripcion;
import com.goram.clinic.suscripcion.CobroAutomatico;
import com.goram.clinic.suscripcion.CobroSuscripcion;
import com.goram.clinic.suscripcion.EstadoSuscripcion;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenant.EstadoTenant;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que el dueño de GoRam necesita para operar: ver todas las clinicas,
 * registrar pagos recibidos por fuera de la pasarela (transferencia,
 * efectivo) y suspender o reactivar. Corre con el contexto de super admin.
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private static final int DIAS_CICLO = 30;

    private final TenantRepository tenantRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final AccesoSuscripcion acceso;
    private final BilleteraService billetera;
    private final EntityManager em;
    private final CobroAutomatico cobroAutomatico;
    private final GastoService gastoService;

    /** Sin la cuenta de demostracion: no es una clinica real. */
    public record Resumen(long clinicas, long activas, long porCobrar, long suspendidas, BigDecimal ingresoMensual,
                          long nuevasEsteMes, BigDecimal cobradoEsteMes,
                          // gastos de operar GoRam al mes (los anuales /12) y lo que queda
                          BigDecimal gastoMensual, BigDecimal gananciaMensual) {
    }

    private static boolean esDemo(Clinica c) {
        return DemoSeedService.EMAIL.equalsIgnoreCase(c.adminEmail());
    }

    public record Clinica(UUID id, String nombre, String nit, String tipoPractica, String estadoClinica, Instant registradaEn,
                          String adminNombre, String adminEmail, String telefono,
                          String plan, BigDecimal precioMensual, String estadoSuscripcion, boolean requierePago,
                          Instant proximaFechaCobro, Instant ultimoPagoEn, long usuarios, long pacientes, long consultas30Dias,
                          String codigoReferido, BigDecimal premioReferido, BigDecimal saldoBilletera,
                          long invitadas, long invitadasPagadas, String invitadaPor,
                          // precioMensual ya es el que paga; precioPlan el de lista
                          boolean precioEspecial, BigDecimal precioPlan,
                          // con tarjeta afiliada al cobro automatico de Wompi
                          boolean cobroAutomatico, String pais,
                          // prueba gratis de 7 dias (campana); null si entro pagando
                          Instant pruebaHasta, long citas) {
    }

    public record PagoAdmin(UUID id, BigDecimal monto, String metodo, String estado, String referencia, Instant creadoEn) {
    }

    @Transactional(readOnly = true)
    public List<Clinica> clinicas() {
        Map<UUID, Long> usuarios = conteo("select tenant_id, count(*) from usuarios where activo and tenant_id is not null group by tenant_id");
        Map<UUID, Long> pacientes = conteo("select tenant_id, count(*) from pacientes where activo group by tenant_id");
        Map<UUID, Long> citas = conteo("select tenant_id, count(*) from citas group by tenant_id");
        Map<UUID, Long> consultas = conteo("select tenant_id, count(*) from consultas where creado_en > now() - interval '30 days' group by tenant_id");
        Map<UUID, Object[]> admins = new HashMap<>();
        for (Object r : em.createNativeQuery("""
                select distinct on (tenant_id) tenant_id, nombre, email from usuarios
                where rol = 'ADMIN_CLINICA' and tenant_id is not null order by tenant_id, creado_en""").getResultList()) {
            Object[] f = (Object[]) r;
            admins.put((UUID) f[0], f);
        }
        Map<UUID, Instant> ultimoPago = new HashMap<>();
        for (Object r : em.createNativeQuery("select tenant_id, max(creado_en) from pagos where estado = 'EXITOSO' group by tenant_id").getResultList()) {
            Object[] f = (Object[]) r;
            ultimoPago.put((UUID) f[0], instante(f[1]));
        }
        Map<UUID, Suscripcion> subs = new HashMap<>();
        suscripcionRepository.findAll().forEach(s -> subs.put(s.getTenant().getId(), s));
        Map<UUID, BigDecimal> saldos = new HashMap<>();
        for (Object r : em.createNativeQuery("select tenant_id, sum(monto) from movimientos_billetera group by tenant_id").getResultList()) {
            Object[] f = (Object[]) r;
            saldos.put((UUID) f[0], new BigDecimal(f[1].toString()));
        }
        Map<UUID, Long> invitadas = conteo("select tenant_id, count(*) from referidos group by tenant_id");
        Map<UUID, Long> pagadas = conteo("select tenant_id, count(*) from referidos where premiado_en is not null group by tenant_id");
        List<Tenant> tenants = tenantRepository.findAll();
        Map<UUID, String> nombres = new HashMap<>();
        tenants.forEach(t -> nombres.put(t.getId(), t.getNombre()));

        return tenants.stream()
                .map(t -> {
                    Suscripcion s = subs.get(t.getId());
                    Object[] a = admins.get(t.getId());
                    return new Clinica(t.getId(), t.getNombre(), t.getNit(), t.getTipoPractica().name(), t.getEstado().name(), t.getCreadoEn(),
                            a == null ? null : (String) a[1], a == null ? null : (String) a[2], t.getTelefono(),
                            s == null ? null : s.getPlan().getNombre(), s == null ? null : CobroSuscripcion.precio(s),
                            s == null ? null : s.getEstado().name(), s == null || acceso.requierePago(s),
                            s == null ? null : s.getProximaFechaCobro(), ultimoPago.get(t.getId()),
                            usuarios.getOrDefault(t.getId(), 0L), pacientes.getOrDefault(t.getId(), 0L), consultas.getOrDefault(t.getId(), 0L),
                            t.getCodigoReferido(), t.getPremioReferido(), saldos.getOrDefault(t.getId(), BigDecimal.ZERO),
                            invitadas.getOrDefault(t.getId(), 0L), pagadas.getOrDefault(t.getId(), 0L),
                            t.getReferidoPor() == null ? null : nombres.get(t.getReferidoPor()),
                            t.getPrecioEspecial() != null, s == null ? null : s.getPlan().getPrecioMensual(),
                            s != null && s.getRecurrenteAfiliadoEn() != null, t.getPais().name(),
                            s == null ? null : s.getPruebaHasta(), citas.getOrDefault(t.getId(), 0L));
                })
                .sorted(Comparator.comparing(Clinica::registradaEn).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public Resumen resumen() {
        List<Clinica> todas = clinicas().stream().filter(c -> !esDemo(c)).toList();
        Instant inicioMes = LocalDate.now(com.goram.clinic.agenda.DisponibilidadService.ZONA).withDayOfMonth(1)
                .atStartOfDay(com.goram.clinic.agenda.DisponibilidadService.ZONA).toInstant();
        BigDecimal ingreso = todas.stream()
                .filter(c -> "ACTIVA".equals(c.estadoSuscripcion()) && "ACTIVO".equals(c.estadoClinica()) && c.precioMensual() != null)
                .map(Clinica::precioMensual).reduce(BigDecimal.ZERO, BigDecimal::add);
        Object cobrado = em.createNativeQuery("""
                        select coalesce(sum(p.monto), 0) from pagos p
                        where p.estado = 'EXITOSO' and p.creado_en >= :desde
                          and not exists (select 1 from usuarios u where u.tenant_id = p.tenant_id and lower(u.email) = lower(:demo))""")
                .setParameter("desde", inicioMes).setParameter("demo", DemoSeedService.EMAIL).getSingleResult();
        BigDecimal gasto = gastoService.totalMensual();
        return new Resumen(
                todas.size(),
                todas.stream().filter(c -> !c.requierePago() && "ACTIVO".equals(c.estadoClinica())
                        && !(c.pruebaHasta() != null && c.ultimoPagoEn() == null)).count(),
                todas.stream().filter(c -> c.requierePago() && !"SUSPENDIDA".equals(c.estadoSuscripcion()) && "ACTIVO".equals(c.estadoClinica())).count(),
                todas.stream().filter(c -> "SUSPENDIDA".equals(c.estadoSuscripcion()) || "SUSPENDIDO".equals(c.estadoClinica())).count(),
                ingreso,
                todas.stream().filter(c -> c.registradaEn().isAfter(inicioMes)).count(),
                new BigDecimal(cobrado.toString()),
                gasto,
                ingreso.subtract(gasto));
    }

    @Transactional(readOnly = true)
    public List<PagoAdmin> pagos(UUID tenantId) {
        Suscripcion s = suscripcion(tenantId);
        return pagoRepository.findBySuscripcionIdOrderByCreadoEnDesc(s.getId()).stream()
                .map(p -> new PagoAdmin(p.getId(), p.getMonto(), p.getMetodo(), p.getEstado().name(), p.getReferenciaPasarela(), p.getCreadoEn()))
                .toList();
    }

    /** Pago recibido por fuera de la pasarela: activa la suscripcion y adelanta el proximo cobro. */
    @Transactional
    public Clinica registrarPagoManual(UUID tenantId, int meses, String referencia) {
        if (meses < 1 || meses > 12) {
            throw new BadRequestException("Registre entre 1 y 12 meses");
        }
        Suscripcion s = suscripcion(tenantId);
        BigDecimal monto = CobroSuscripcion.precio(s).multiply(BigDecimal.valueOf(meses));
        Pago pago = pagoRepository.save(Pago.builder()
                .tenant(s.getTenant())
                .suscripcion(s)
                .monto(monto)
                .metodo("MANUAL")
                .estado(EstadoPago.EXITOSO)
                .referenciaPasarela(referencia == null || referencia.isBlank() ? "Registrado por GoRam" : referencia.trim())
                .build());
        // una invitada que paga por transferencia tambien premia a quien la invito
        billetera.acreditarReferido(tenantId, pago.getId());
        // si estaba al dia se suma al periodo vigente; si estaba atrasada, cuenta desde hoy
        Instant desde = s.getEstado() == EstadoSuscripcion.ACTIVA && s.getProximaFechaCobro().isAfter(Instant.now())
                ? s.getProximaFechaCobro() : Instant.now();
        s.setProximaFechaCobro(desde.plus((long) DIAS_CICLO * meses, ChronoUnit.DAYS));
        s.setEstado(EstadoSuscripcion.ACTIVA);
        suscripcionRepository.save(s);
        acceso.olvidar(tenantId);
        return buscar(tenantId);
    }

    /** Cuanto gana esta clinica por cada invitada que paga (por defecto $3). */
    @Transactional
    public Clinica cambiarPremioReferido(UUID tenantId, BigDecimal monto) {
        Tenant t = tenantRepository.findById(tenantId).orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
        t.setPremioReferido(monto.setScale(2, java.math.RoundingMode.HALF_UP));
        tenantRepository.save(t);
        return buscar(tenantId);
    }

    /** Mensualidad pactada con esta clinica; null vuelve al precio del plan. */
    @Transactional
    public Clinica cambiarPrecioEspecial(UUID tenantId, BigDecimal monto) {
        Tenant t = tenantRepository.findById(tenantId).orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
        // su cobro automatico cobraria el monto anterior: se desactiva y la clinica lo vuelve a activar
        suscripcionRepository.findByTenantId(tenantId).ifPresent(s -> {
            cobroAutomatico.quitar(s);
            suscripcionRepository.save(s);
        });
        t.setPrecioEspecial(monto == null ? null : monto.setScale(2, java.math.RoundingMode.HALF_UP));
        tenantRepository.save(t);
        return buscar(tenantId);
    }

    /** Suspension manual (abuso, peticion de la clinica): impide ingresar. */
    @Transactional
    public Clinica cambiarEstado(UUID tenantId, boolean activa) {
        Tenant t = tenantRepository.findById(tenantId).orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
        t.setEstado(activa ? EstadoTenant.ACTIVO : EstadoTenant.SUSPENDIDO);
        tenantRepository.save(t);
        acceso.olvidar(tenantId);
        return buscar(tenantId);
    }

    private Clinica buscar(UUID tenantId) {
        em.flush();
        return clinicas().stream().filter(c -> c.id().equals(tenantId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
    }

    private Suscripcion suscripcion(UUID tenantId) {
        return suscripcionRepository.findByTenantId(tenantId).orElseThrow(() -> new NotFoundException("La clínica no tiene suscripción"));
    }

    private Map<UUID, Long> conteo(String sql) {
        Map<UUID, Long> m = new HashMap<>();
        for (Object r : em.createNativeQuery(sql).getResultList()) {
            Object[] f = (Object[]) r;
            m.put((UUID) f[0], ((Number) f[1]).longValue());
        }
        return m;
    }

    private static Instant instante(Object o) {
        if (o instanceof Instant i) return i;
        if (o instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (o instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }
}
