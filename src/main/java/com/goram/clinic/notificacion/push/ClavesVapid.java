package com.goram.clinic.notificacion.push;

import com.goram.clinic.tenancy.TenantContext;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Par de claves VAPID del servidor. Se genera una sola vez y se guarda en la
 * base (tabla claves_vapid): no hay secretos en el repositorio y las
 * suscripciones siguen validas entre reinicios.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ClavesVapid {

    private final JdbcTemplate jdbc;
    private volatile String publicaB64;
    private volatile PrivateKey privada;

    @EventListener(ApplicationReadyEvent.class)
    public void cargar() {
        TenantContext.set(null, true);
        try {
            List<Map<String, Object>> filas = jdbc.queryForList("SELECT publica, privada FROM claves_vapid WHERE id = 1");
            if (filas.isEmpty()) {
                KeyPair par = WebPushCifrado.nuevoParP256();
                String publica = WebPushCifrado.b64url(WebPushCifrado.crudo((ECPublicKey) par.getPublic()));
                String priv = Base64.getEncoder().encodeToString(par.getPrivate().getEncoded());
                jdbc.update("INSERT INTO claves_vapid (id, publica, privada) VALUES (1, ?, ?) ON CONFLICT (id) DO NOTHING", publica, priv);
                filas = jdbc.queryForList("SELECT publica, privada FROM claves_vapid WHERE id = 1");
                log.info("Claves VAPID generadas para notificaciones push");
            }
            publicaB64 = (String) filas.get(0).get("publica");
            privada = KeyFactory.getInstance("EC").generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode((String) filas.get(0).get("privada"))));
        } catch (Exception e) {
            log.error("No se pudieron preparar las claves VAPID; las notificaciones push quedan desactivadas", e);
        } finally {
            TenantContext.clear();
        }
    }

    public boolean listas() {
        return publicaB64 != null && privada != null;
    }

    public String publica() {
        return publicaB64;
    }

    PrivateKey privada() {
        return privada;
    }
}
