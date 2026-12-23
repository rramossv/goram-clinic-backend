package com.goram.clinic.embudo;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Embudo del registro: cada paso del formulario (lo manda el navegador) y cada
 * intento fallido o completado (lo anota el servidor). Nunca guarda la
 * contrasena ni el correo. Si algo falla al anotar, el registro sigue igual.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbudoRegistroService {

    /** Pasos que puede mandar el navegador; ERROR y COMPLETO solo los anota el servidor. */
    public static final Set<String> PASOS_NAVEGADOR = Set.of("ABRIO", "EMPEZO", "ENVIO", "ERROR_CLIENTE", "ERROR_RED");

    private static final int MAX_POR_HORA = 120;

    private final JdbcTemplate jdbc;
    // limite sencillo por IP para el endpoint publico (evita llenar la tabla)
    private final Map<String, AtomicInteger> porIp = new ConcurrentHashMap<>();
    private volatile Instant ventana = Instant.now();

    public record Evento(String paso, String intento, String tipoError, String campo, String origen,
                         String userAgent, boolean prueba, UUID tenantId) {
    }

    public void anotar(Evento e) {
        try {
            jdbc.update("""
                            INSERT INTO registro_eventos (intento, paso, tipo_error, campo, origen, dispositivo, prueba, tenant_id)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                    recortar(e.intento(), 64), e.paso(), recortar(e.tipoError(), 40), recortar(e.campo(), 40),
                    recortar(e.origen(), 500), dispositivo(e.userAgent()), e.prueba(), e.tenantId());
        } catch (RuntimeException ex) {
            log.warn("No se pudo anotar el paso {} del registro: {}", e.paso(), ex.getMessage());
        }
    }

    /** false si esa IP ya mando demasiados pasos esta hora. */
    public boolean permitir(String ip) {
        Instant ahora = Instant.now();
        if (Duration.between(ventana, ahora).toHours() >= 1) {
            porIp.clear();
            ventana = ahora;
        }
        return porIp.computeIfAbsent(ip == null ? "?" : ip, k -> new AtomicInteger()).incrementAndGet() <= MAX_POR_HORA;
    }

    static String dispositivo(String ua) {
        if (ua == null) {
            return null;
        }
        String u = ua.toLowerCase(Locale.ROOT);
        if (u.contains("instagram")) {
            return "instagram";
        }
        if (u.contains("fban") || u.contains("fbav") || u.contains("fb_iab")) {
            return "facebook";
        }
        if (u.contains("iphone") || u.contains("ipad")) {
            return "iphone";
        }
        if (u.contains("android")) {
            return "android";
        }
        return "escritorio";
    }

    private static String recortar(String v, int max) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = v.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    // ---- panel del dueno ----

    public record PasoConteo(String paso, long personas) {
    }

    public record ErrorConteo(String paso, String tipoError, String campo, long veces) {
    }

    public record RegistroReciente(Instant fecha, String clinica, String nombre, String email, String telefono,
                                   String origen, boolean prueba, String plan) {
    }

    public record Embudo(int dias, List<PasoConteo> pasos, List<ErrorConteo> errores, List<RegistroReciente> registros) {
    }

    public Embudo embudo(int dias) {
        Timestamp desde = Timestamp.from(Instant.now().minus(Duration.ofDays(dias)));
        List<PasoConteo> pasos = jdbc.query("""
                        SELECT paso, count(DISTINCT coalesce(intento, id::text)) FROM registro_eventos
                        WHERE creado_en >= ? AND prueba GROUP BY paso""",
                (rs, i) -> new PasoConteo(rs.getString(1), rs.getLong(2)), desde);
        List<ErrorConteo> errores = jdbc.query("""
                        SELECT paso, coalesce(tipo_error, ''), coalesce(campo, ''), count(*) FROM registro_eventos
                        WHERE creado_en >= ? AND paso LIKE 'ERROR%' GROUP BY 1, 2, 3 ORDER BY 4 DESC LIMIT 30""",
                (rs, i) -> new ErrorConteo(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)), desde);
        List<RegistroReciente> registros = jdbc.query("""
                        SELECT t.creado_en, t.nombre,
                               (SELECT u.nombre FROM usuarios u WHERE u.tenant_id = t.id AND u.rol = 'ADMIN_CLINICA' ORDER BY u.creado_en LIMIT 1),
                               (SELECT u.email FROM usuarios u WHERE u.tenant_id = t.id AND u.rol = 'ADMIN_CLINICA' ORDER BY u.creado_en LIMIT 1),
                               t.telefono, t.origen_campana, s.prueba_hasta IS NOT NULL, p.nombre
                        FROM tenants t
                        LEFT JOIN suscripciones s ON s.tenant_id = t.id
                        LEFT JOIN planes p ON p.id = s.plan_id
                        WHERE t.creado_en >= ? ORDER BY t.creado_en DESC LIMIT 50""",
                (rs, i) -> new RegistroReciente(rs.getTimestamp(1).toInstant(), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getBoolean(7), rs.getString(8)), desde);
        return new Embudo(dias, pasos, errores, registros);
    }
}
