package com.goram.clinic.pago.wompi;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * API REST de Wompi El Salvador (docs.wompi.sv). Autenticacion OAuth2
 * client_credentials con el App ID y el API Secret del aplicativo; el mismo
 * API Secret firma (HMAC-SHA256) los webhooks y el regreso del cliente.
 * El modo de pruebas no tiene URLs propias: se elige en el panel de Wompi y
 * las transacciones llegan con esReal=false.
 */
@Component
@Slf4j
public class WompiCliente {

    public record Enlace(String id, String url) {
    }

    public record Transaccion(String id, boolean aprobada, boolean real, BigDecimal monto) {
    }

    private final String appId;
    private final String apiSecret;
    private final String urlId;
    private final RestClient api;
    private final RestClient identidad;

    private String token;
    private Instant tokenVence = Instant.EPOCH;

    public WompiCliente(@Value("${wompi.app-id:}") String appId,
                        @Value("${wompi.api-secret:}") String apiSecret,
                        @Value("${wompi.url-api:https://api.wompi.sv}") String urlApi,
                        @Value("${wompi.url-id:https://id.wompi.sv}") String urlId) {
        this.appId = appId.trim();
        this.apiSecret = apiSecret.trim();
        this.urlId = urlId;
        // El cortafuegos de Wompi (Azure Application Gateway) responde 403 a
        // pedidos HTTP/2 con el cuerpo en partes, que es lo que el cliente de
        // Java manda por defecto: HTTP/1.1 y cuerpo completo con Content-Length.
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory directa = new JdkClientHttpRequestFactory(http);
        directa.setReadTimeout(Duration.ofSeconds(20));
        BufferingClientHttpRequestFactory fabrica = new BufferingClientHttpRequestFactory(directa);
        this.api = RestClient.builder().baseUrl(urlApi).requestFactory(fabrica)
                .defaultHeader(HttpHeaders.USER_AGENT, "GoRamClinic/1.0").build();
        this.identidad = RestClient.builder().requestFactory(fabrica)
                .defaultHeader(HttpHeaders.USER_AGENT, "GoRamClinic/1.0").build();
    }

    /** Sin credenciales el sistema sigue con el procesador simulado. */
    public boolean configurado() {
        return !appId.isBlank() && !apiSecret.isBlank();
    }

    /** Enlace de un solo uso por el monto exacto (no editable). */
    public Enlace crearEnlace(String referencia, BigDecimal monto, String producto, String urlRedirect, String urlWebhook) {
        Map<String, Object> configuracion = new LinkedHashMap<>();
        configuracion.put("urlRedirect", urlRedirect);
        configuracion.put("esMontoEditable", false);
        configuracion.put("esCantidadEditable", false);
        configuracion.put("cantidadPorDefecto", 1);
        configuracion.put("urlWebhook", urlWebhook);
        configuracion.put("notificarTransaccionCliente", true);

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("identificadorEnlaceComercio", referencia);
        cuerpo.put("monto", monto);
        cuerpo.put("nombreProducto", producto);
        cuerpo.put("configuracion", configuracion);
        cuerpo.put("limitesDeUso", Map.of("cantidadMaximaPagosExitosos", 1));

        JsonNode r = api.post().uri("/EnlacePago")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .body(cuerpo)
                .retrieve()
                .body(JsonNode.class);
        if (r == null || r.path("urlEnlace").asText().isBlank()) {
            throw new IllegalStateException("Wompi no devolvió el enlace de pago");
        }
        return new Enlace(r.path("idEnlace").asText(), r.path("urlEnlace").asText());
    }

    /**
     * Enlace de cargo recurrente (docs.wompi.sv, EnlacePagoRecurrente): Wompi
     * cobra el monto cada mes el diaDePago a quien se afilie al enlace.
     */
    public Enlace crearRecurrente(String nombre, BigDecimal monto, int diaDePago, String descripcion) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("diaDePago", diaDePago);
        cuerpo.put("nombre", nombre);
        cuerpo.put("idAplicativo", appId);
        cuerpo.put("monto", monto);
        cuerpo.put("descripcionProducto", descripcion);
        JsonNode r = api.post().uri("/EnlacePagoRecurrente")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .body(cuerpo)
                .retrieve()
                .body(JsonNode.class);
        if (r == null || r.path("idEnlace").asText().isBlank() || r.path("urlEnlace").asText().isBlank()) {
            throw new IllegalStateException("Wompi no devolvió el enlace de cobro automático");
        }
        return new Enlace(r.path("idEnlace").asText(), r.path("urlEnlace").asText());
    }

    /** Desactiva el enlace recurrente: Wompi deja de cobrarlo. Devuelve estaActivo tras la llamada. */
    public boolean desactivarRecurrente(String id) {
        JsonNode r = api.post().uri("/EnlacePagoRecurrente/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .retrieve()
                .body(JsonNode.class);
        return r != null && r.path("estaActivo").asBoolean(false);
    }

    /** Cuantas tarjetas estan afiliadas al enlace recurrente. */
    public int suscritosRecurrente(String id) {
        JsonNode r = api.get().uri("/EnlacePagoRecurrente/{id}/suscripciones", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(JsonNode.class);
        return r != null && r.isArray() ? r.size() : 0;
    }

    /** La verdad sobre una transaccion, preguntada directo a Wompi. */
    public Transaccion consultar(String idTransaccion) {
        JsonNode r = api.get().uri("/TransaccionCompra/{id}", idTransaccion)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(JsonNode.class);
        if (r == null) {
            throw new IllegalStateException("Wompi no devolvió la transacción " + idTransaccion);
        }
        return new Transaccion(
                r.path("idTransaccion").asText(idTransaccion),
                r.path("esAprobada").asBoolean(false),
                r.path("esReal").asBoolean(false),
                monto(r.path("monto")));
    }

    // Wompi puede mandarlo como numero o como texto
    private static BigDecimal monto(JsonNode n) {
        try {
            return n.isMissingNode() || n.isNull() ? null : new BigDecimal(n.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * HMAC-SHA256 con el API Secret, comparado en tiempo constante. La guia de
     * Wompi muestra hexadecimal; se acepta tambien Base64 por si el webhook lo
     * manda asi (sigue siendo la misma firma con el mismo secreto).
     */
    public boolean firmaValida(byte[] datos, String hash) {
        if (hash == null || hash.isBlank() || !configurado()) {
            return false;
        }
        byte[] firma = hmacBytes(datos);
        String recibido = hash.trim();
        boolean hex = MessageDigest.isEqual(HexFormat.of().formatHex(firma).getBytes(StandardCharsets.US_ASCII),
                recibido.toLowerCase().getBytes(StandardCharsets.US_ASCII));
        boolean base64 = MessageDigest.isEqual(java.util.Base64.getEncoder().encodeToString(firma).getBytes(StandardCharsets.US_ASCII),
                recibido.getBytes(StandardCharsets.US_ASCII));
        return hex || base64;
    }

    public boolean firmaValida(String datos, String hash) {
        return firmaValida(datos.getBytes(StandardCharsets.UTF_8), hash);
    }

    /** Para el registro cuando una firma no coincide: formato recibido, sin exponer el secreto. */
    public String describirFirma(byte[] datos, String hash) {
        if (hash == null) {
            return "sin header de firma";
        }
        String h = hash.trim();
        String esperado = HexFormat.of().formatHex(hmacBytes(datos));
        return "recibida len=" + h.length() + " inicio=" + h.substring(0, Math.min(10, h.length()))
                + " | esperada(hex) inicio=" + esperado.substring(0, 10) + " | cuerpo=" + datos.length + " bytes";
    }

    private byte[] hmacBytes(byte[] datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(apiSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(datos);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo calcular la firma", e);
        }
    }

    private synchronized String token() {
        if (token != null && Instant.now().isBefore(tokenVence)) {
            return token;
        }
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("audience", "wompi_api");
        form.add("client_id", appId);
        form.add("client_secret", apiSecret);
        JsonNode r = identidad.post().uri(urlId + "/connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        if (r == null || r.path("access_token").asText().isBlank()) {
            throw new IllegalStateException("Wompi no entregó el token de acceso");
        }
        token = r.path("access_token").asText();
        // un minuto de margen antes de que venza
        tokenVence = Instant.now().plusSeconds(Math.max(60, r.path("expires_in").asLong(3600) - 60));
        return token;
    }
}
