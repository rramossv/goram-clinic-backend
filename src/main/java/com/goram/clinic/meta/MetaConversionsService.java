package com.goram.clinic.meta;

import com.goram.clinic.tenancy.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Conversions API de Meta: avisa desde el servidor la prueba iniciada
 * (StartTrial, con el mismo event_id que el Pixel del navegador para que Meta
 * no la cuente doble) y el primer pago de cada clinica (Purchase, con el id de
 * la transaccion de Wompi). Solo datos del medico que se registra, nunca de
 * pacientes; correo, telefono, id y pais van con SHA-256.
 *
 * Todo es @Async y nada de aqui puede romper un registro o un pago: sin token
 * no se envia nada, y cualquier error de Meta solo queda en el log.
 */
@Service
@Slf4j
public class MetaConversionsService {

    private static final String API = "https://graph.facebook.com/v23.0";

    private final JdbcTemplate jdbc;
    private final RestClient http;
    private final String pixelId;
    private final String token;
    private final String codigoPrueba;
    private final String urlFrontend;

    public MetaConversionsService(JdbcTemplate jdbc,
                                  @Value("${meta.pixel-id:}") String pixelId,
                                  @Value("${meta.capi-token:}") String token,
                                  @Value("${meta.test-event-code:}") String codigoPrueba,
                                  @Value("${frontend.url:http://localhost:5173}") String urlFrontend) {
        this.jdbc = jdbc;
        this.pixelId = pixelId == null ? "" : pixelId.trim();
        this.token = token == null ? "" : token.trim();
        this.codigoPrueba = codigoPrueba == null ? "" : codigoPrueba.trim();
        this.urlFrontend = urlFrontend;
        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(Duration.ofSeconds(5));
        tiempos.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(API).requestFactory(tiempos).build();
    }

    public boolean activo() {
        return !pixelId.isEmpty() && !token.isEmpty();
    }

    /** StartTrial: la clinica creo su cuenta con la prueba gratis de 7 dias. */
    @Async
    public void pruebaIniciada(UUID tenantId, String eventId) {
        enviar(tenantId, "StartTrial", eventId, "/registro", valor -> Map.of(
                "value", valor, "currency", "USD", "predicted_ltv", valor.multiply(BigDecimal.valueOf(12))));
    }

    /** Purchase: primer pago aprobado por Wompi (las mensualidades no). */
    @Async
    public void primerPago(UUID tenantId, String idTransaccion, BigDecimal monto) {
        enviar(tenantId, "Purchase", idTransaccion, "/pago-wompi", valor -> Map.of("value", monto, "currency", "USD"));
    }

    private void enviar(UUID tenantId, String evento, String eventId, String ruta,
                        java.util.function.Function<BigDecimal, Map<String, Object>> datos) {
        if (!activo()) {
            log.debug("Meta CAPI sin configurar: no se envia {}", evento);
            return;
        }
        try {
            Clinica c = clinica(tenantId);
            if (c == null) {
                return;
            }
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("data", List.of(evento(evento, eventId, urlFrontend + ruta, c, datos.apply(c.precio()), Instant.now())));
            if (!codigoPrueba.isEmpty()) {
                cuerpo.put("test_event_code", codigoPrueba);
            }
            // el token va en el cuerpo y no en la URL: asi no aparece en ningun log
            cuerpo.put("access_token", token);
            http.post().uri("/{pixel}/events", pixelId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Meta CAPI: {} enviado (clinica {}, evento {})", evento, tenantId, eventId);
        } catch (Exception e) {
            log.warn("Meta CAPI: no se pudo enviar {} de la clinica {}: {}", evento, tenantId, e.getMessage());
        }
    }

    /** Lo que Meta necesita de la clinica; corre fuera de la peticion, por eso con el bypass de RLS. */
    record Clinica(String email, String telefono, String pais, String fbp, String fbc, String ip, String userAgent,
                   UUID tenantId, BigDecimal precio) {
    }

    private Clinica clinica(UUID tenantId) {
        TenantContext.set(null, true);
        try {
            List<Clinica> filas = jdbc.query("""
                    select (select u.email from usuarios u where u.tenant_id = t.id and u.rol = 'ADMIN_CLINICA'
                             order by u.creado_en limit 1) as email,
                           t.telefono, t.pais, t.meta_fbp, t.meta_fbc, t.meta_ip, t.meta_user_agent,
                           coalesce(t.precio_especial, p.precio_mensual) as precio
                    from tenants t
                    join suscripciones s on s.tenant_id = t.id
                    join planes p on p.id = s.plan_id
                    where t.id = ?""",
                    (rs, i) -> new Clinica(rs.getString("email"), rs.getString("telefono"), rs.getString("pais"),
                            rs.getString("meta_fbp"), rs.getString("meta_fbc"), rs.getString("meta_ip"),
                            rs.getString("meta_user_agent"), tenantId, rs.getBigDecimal("precio")),
                    tenantId);
            return filas.isEmpty() ? null : filas.get(0);
        } finally {
            TenantContext.clear();
        }
    }

    /** Un evento del formato de la Conversions API. Separado para probarlo sin red. */
    static Map<String, Object> evento(String nombre, String eventId, String url, Clinica c, Map<String, Object> custom,
                                      Instant ahora) {
        Map<String, Object> usuario = new LinkedHashMap<>();
        agregarHash(usuario, "em", c.email() == null ? null : c.email().trim().toLowerCase(Locale.ROOT));
        agregarHash(usuario, "ph", telefonoInternacional(c.telefono(), c.pais()));
        agregarHash(usuario, "external_id", c.tenantId().toString());
        agregarHash(usuario, "country", c.pais() == null ? "sv" : c.pais().toLowerCase(Locale.ROOT));
        // estos cuatro van sin hash, como pide Meta
        poner(usuario, "fbp", c.fbp());
        poner(usuario, "fbc", c.fbc());
        poner(usuario, "client_ip_address", c.ip());
        poner(usuario, "client_user_agent", c.userAgent());

        Map<String, Object> e = new LinkedHashMap<>();
        e.put("event_name", nombre);
        e.put("event_time", ahora.getEpochSecond());
        if (eventId != null && !eventId.isBlank()) {
            e.put("event_id", eventId);
        }
        e.put("action_source", "website");
        e.put("event_source_url", url);
        e.put("user_data", usuario);
        e.put("custom_data", custom);
        return e;
    }

    private static void agregarHash(Map<String, Object> m, String clave, String valor) {
        if (valor != null && !valor.isBlank()) {
            m.put(clave, List.of(sha256(valor)));
        }
    }

    private static void poner(Map<String, Object> m, String clave, String valor) {
        if (valor != null && !valor.isBlank()) {
            m.put(clave, valor);
        }
    }

    static String sha256(String valor) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final Map<String, String> PREFIJOS = Map.of(
            "SV", "503", "GT", "502", "HN", "504", "NI", "505", "CR", "506", "PA", "507", "MX", "52");

    /** "7000-0000" de El Salvador -> "50370000000": solo digitos y con el codigo del pais. */
    static String telefonoInternacional(String telefono, String pais) {
        if (telefono == null) {
            return null;
        }
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.isEmpty()) {
            return null;
        }
        String prefijo = PREFIJOS.getOrDefault(pais == null ? "SV" : pais, "503");
        int locales = "MX".equals(pais) ? 10 : 8;
        return digitos.length() == locales ? prefijo + digitos : digitos;
    }

    /** IP de quien hace la peticion: Caddy la pone primera en X-Forwarded-For. */
    public static String ipDe(HttpServletRequest request) {
        String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) {
            return reenviada.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
