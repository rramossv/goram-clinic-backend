package com.goram.clinic.notificacion.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class PushService {

    public record Mensaje(String titulo, String cuerpo, String url, String etiqueta) {
    }

    private final ClavesVapid claves;
    private final PushSuscripcionRepository suscripciones;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transaccion;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${push.contacto:mailto:soporte@goramclinic.com}")
    private String contacto;

    /**
     * Envia a todos los dispositivos del usuario. El llamador ya fijo el
     * contexto de RLS (request del usuario o job con super admin). El envio
     * es asincrono: no demora la respuesta al usuario.
     */
    public int enviarAUsuario(UUID usuarioId, Mensaje mensaje) {
        if (!claves.listas()) {
            return 0;
        }
        List<PushSuscripcion> destinos = suscripciones.findByUsuarioId(usuarioId);
        destinos.forEach(s -> enviar(s.getEndpoint(), s.getP256dh(), s.getAuth(), mensaje));
        return destinos.size();
    }

    public CompletableFuture<Integer> enviar(String endpoint, String p256dh, String auth, Mensaje mensaje) {
        try {
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("title", mensaje.titulo());
            datos.put("body", mensaje.cuerpo());
            datos.put("url", mensaje.url());
            datos.put("tag", mensaje.etiqueta());
            byte[] cuerpo = WebPushCifrado.cifrar(objectMapper.writeValueAsBytes(datos),
                    WebPushCifrado.desdeB64url(p256dh), WebPushCifrado.desdeB64url(auth));

            URI uri = URI.create(endpoint);
            String audiencia = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
            String jwt = WebPushCifrado.jwtVapid(audiencia, contacto, claves.privada(), Instant.now().plusSeconds(12 * 3600).getEpochSecond());

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "3600")
                    .header("Urgency", "high")
                    .header("Authorization", "vapid t=" + jwt + ", k=" + claves.publica())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo))
                    .build();

            return http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(respuesta -> {
                int estado = respuesta.statusCode();
                if (estado == 404 || estado == 410) {
                    // el navegador revoco el permiso o la suscripcion vencio
                    eliminar(endpoint);
                } else if (estado >= 400) {
                    log.warn("El servicio push respondio {}: {}", estado, respuesta.body());
                }
                return estado;
            }).exceptionally(error -> {
                log.warn("No se pudo entregar una notificacion push: {}", error.getMessage());
                return -1;
            });
        } catch (Exception e) {
            log.warn("No se pudo preparar una notificacion push", e);
            return CompletableFuture.completedFuture(-1);
        }
    }

    private void eliminar(String endpoint) {
        TenantContext.set(null, true);
        try {
            transaccion.executeWithoutResult(t -> suscripciones.findByEndpoint(endpoint).ifPresent(suscripciones::delete));
        } finally {
            TenantContext.clear();
        }
    }
}
