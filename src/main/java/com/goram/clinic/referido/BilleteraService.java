package com.goram.clinic.referido;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Saldo de referidos de cada clinica (V25). El saldo es la suma de
 * movimientos_billetera: los premios entran en positivo y lo que se usa para
 * pagar la mensualidad sale en negativo. Todo corre dentro de la transaccion
 * de quien llama.
 */
@Service
@RequiredArgsConstructor
public class BilleteraService {

    public static final String PREMIO_REFERIDO = "PREMIO_REFERIDO";
    public static final String PAGO_MENSUALIDAD = "PAGO_MENSUALIDAD";

    private final EntityManager em;

    public record Movimiento(BigDecimal monto, String tipo, String descripcion, Instant creadoEn) {
    }

    public record Invitada(String nombreClinica, Instant registradaEn, Instant premiadaEn, BigDecimal monto) {
    }

    public BigDecimal saldo(UUID tenantId) {
        Object total = em.createNativeQuery("select coalesce(sum(monto), 0) from movimientos_billetera where tenant_id = :t")
                .setParameter("t", tenantId).getSingleResult();
        return new BigDecimal(total.toString());
    }

    /** Evita que dos cobros simultaneos de la misma clinica usen el mismo saldo. */
    public void bloquear(UUID tenantId) {
        em.createNativeQuery("select id from tenants where id = :t for update").setParameter("t", tenantId).getResultList();
    }

    public void descontar(UUID tenantId, BigDecimal monto, String descripcion, UUID pagoId) {
        em.flush();
        em.createNativeQuery("""
                        insert into movimientos_billetera (tenant_id, monto, tipo, descripcion, pago_id)
                        values (:t, :m, :tipo, :d, :p)""")
                .setParameter("t", tenantId)
                .setParameter("m", monto.negate())
                .setParameter("tipo", PAGO_MENSUALIDAD)
                .setParameter("d", descripcion)
                .setParameter("p", pagoId)
                .executeUpdate();
    }

    /** Premia (una sola vez) a la clinica que invito a esta; ver acreditar_referido en V25. */
    public void acreditarReferido(UUID tenantPagador, UUID pagoId) {
        em.flush();
        em.createNativeQuery("select acreditar_referido(:t, :p)")
                .setParameter("t", tenantPagador)
                .setParameter("p", pagoId)
                .getSingleResult();
    }

    public void registrarInvitacion(UUID invita, UUID invitada, String nombreClinica) {
        em.flush();
        em.createNativeQuery("insert into referidos (tenant_id, referido_tenant_id, nombre_clinica) values (:a, :b, :n)")
                .setParameter("a", invita)
                .setParameter("b", invitada)
                .setParameter("n", nombreClinica)
                .executeUpdate();
    }

    public List<Movimiento> movimientos(UUID tenantId) {
        List<?> filas = em.createNativeQuery("""
                        select monto, tipo, descripcion, creado_en from movimientos_billetera
                        where tenant_id = :t order by creado_en desc, id desc limit 100""")
                .setParameter("t", tenantId).getResultList();
        return filas.stream().map(o -> {
            Object[] f = (Object[]) o;
            return new Movimiento(new BigDecimal(f[0].toString()), (String) f[1], (String) f[2], instante(f[3]));
        }).toList();
    }

    public List<Invitada> invitadas(UUID tenantId) {
        List<?> filas = em.createNativeQuery("""
                        select nombre_clinica, creado_en, premiado_en, monto_premio from referidos
                        where tenant_id = :t order by creado_en desc""")
                .setParameter("t", tenantId).getResultList();
        return filas.stream().map(o -> {
            Object[] f = (Object[]) o;
            return new Invitada((String) f[0], instante(f[1]), instante(f[2]), f[3] == null ? null : new BigDecimal(f[3].toString()));
        }).toList();
    }

    static Instant instante(Object o) {
        if (o instanceof Instant i) return i;
        if (o instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (o instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        return null;
    }
}
