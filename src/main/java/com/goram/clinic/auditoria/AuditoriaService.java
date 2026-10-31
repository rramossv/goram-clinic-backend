package com.goram.clinic.auditoria;

import com.goram.clinic.tenancy.TenantContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Registro de actividad sobre expedientes, consultas, facturas y personal.
 * Escribe con JdbcTemplate sobre la conexion con tenant (RLS) y nunca hace
 * fallar la accion del usuario: si el registro falla, queda en el log.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditoriaService {

    private final JdbcTemplate jdbc;

    public record Evento(long id, Instant fecha, UUID usuarioId, String usuario, String accion, String entidad,
                         UUID entidadId, UUID pacienteId, String pacienteNombre, String detalle, String ip) {
    }

    public void registrar(UUID usuarioId, String email, String accion, String entidad, UUID entidadId, UUID pacienteId,
                          String detalle, String ip) {
        UUID tenant = TenantContext.getTenantId();
        if (tenant == null) {
            return;
        }
        try {
            jdbc.update("""
                    insert into auditoria (tenant_id, usuario_id, usuario_nombre, accion, entidad, entidad_id, paciente_id, detalle, ip)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    tenant, usuarioId, email, accion, entidad, entidadId, pacienteId, detalle, ip);
        } catch (RuntimeException e) {
            log.error("No se pudo registrar la actividad {} {} {}", accion, entidad, entidadId, e);
        }
    }

    /** El paciente al que pertenece una consulta, una cita o una factura. */
    public UUID pacienteDe(String entidad, UUID id) {
        if (id == null) {
            return null;
        }
        String sql = switch (entidad) {
            case "CONSULTA" -> "select ci.paciente_id from consultas c join citas ci on ci.id = c.cita_id where c.id = ?";
            case "CITA" -> "select paciente_id from citas where id = ?";
            case "FACTURA" -> "select paciente_id from facturas where id = ?";
            default -> null;
        };
        if (sql == null) {
            return null;
        }
        List<UUID> r = jdbc.queryForList(sql, UUID.class, id);
        return r.isEmpty() ? null : r.get(0);
    }

    public List<Evento> buscar(UUID pacienteId, UUID usuarioId, Instant desde, int limite) {
        StringBuilder sql = new StringBuilder("""
                select a.id, a.creado_en, a.usuario_id, coalesce(u.nombre, a.usuario_nombre) as usuario, a.accion, a.entidad,
                       a.entidad_id, a.paciente_id, p.nombre as paciente_nombre, a.detalle, a.ip
                from auditoria a
                left join usuarios u on u.id = a.usuario_id
                left join pacientes p on p.id = a.paciente_id
                where 1 = 1""");
        List<Object> args = new ArrayList<>();
        if (pacienteId != null) {
            sql.append(" and a.paciente_id = ?");
            args.add(pacienteId);
        }
        if (usuarioId != null) {
            sql.append(" and a.usuario_id = ?");
            args.add(usuarioId);
        }
        if (desde != null) {
            sql.append(" and a.creado_en >= ?");
            args.add(java.sql.Timestamp.from(desde));
        }
        sql.append(" order by a.creado_en desc, a.id desc limit ?");
        args.add(Math.max(1, Math.min(limite, 500)));
        return jdbc.query(sql.toString(), (rs, i) -> new Evento(
                rs.getLong("id"),
                rs.getTimestamp("creado_en").toInstant(),
                rs.getObject("usuario_id", UUID.class),
                rs.getString("usuario"),
                rs.getString("accion"),
                rs.getString("entidad"),
                rs.getObject("entidad_id", UUID.class),
                rs.getObject("paciente_id", UUID.class),
                rs.getString("paciente_nombre"),
                rs.getString("detalle"),
                rs.getString("ip")), args.toArray());
    }
}
