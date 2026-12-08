package com.goram.clinic.auth.social;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.UnauthorizedException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.net.MalformedURLException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * "Continuar con Google / Apple": el navegador obtiene un ID token (JWT firmado
 * por el proveedor) y aqui se verifica firma, emisor, audiencia (nuestro
 * client id), vencimiento y que el correo este verificado. Solo entonces se
 * confia en el correo para entrar o registrarse. Sin client id configurado el
 * proveedor queda apagado (y el boton no aparece).
 */
@Service
public class IdentidadSocialService {

    public enum Proveedor { GOOGLE, APPLE }

    public record Identidad(Proveedor proveedor, String email, String nombre) {}

    private record Config(String clientId, List<String> emisores, String jwks) {}

    private final Map<Proveedor, Config> configs;
    private final Map<Proveedor, DefaultJWTProcessor<SecurityContext>> procesadores = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public IdentidadSocialService(@Value("${social.google.client-id:}") String google,
                                  @Value("${social.apple.client-id:}") String apple) {
        this.configs = Map.of(
                Proveedor.GOOGLE, new Config(google.trim(), List.of("https://accounts.google.com", "accounts.google.com"),
                        "https://www.googleapis.com/oauth2/v3/certs"),
                Proveedor.APPLE, new Config(apple.trim(), List.of("https://appleid.apple.com"),
                        "https://appleid.apple.com/auth/keys"));
    }

    /** Pruebas: llaves propias en vez de las de Google/Apple. */
    IdentidadSocialService(String google, String apple, JWKSource<SecurityContext> llaves) {
        this(google, apple);
        for (Proveedor p : Proveedor.values()) {
            DefaultJWTProcessor<SecurityContext> proc = new DefaultJWTProcessor<>();
            proc.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, llaves));
            procesadores.put(p, proc);
        }
    }

    public String clientId(Proveedor p) {
        String id = configs.get(p).clientId();
        return id.isEmpty() ? null : id;
    }

    public Identidad verificar(Proveedor proveedor, String idToken, String nombreSugerido) {
        if (proveedor == null || idToken == null || idToken.isBlank()) {
            throw new BadRequestException("Falta la credencial del proveedor");
        }
        Config c = configs.get(proveedor);
        if (c.clientId().isEmpty()) {
            throw new BadRequestException("Este método de acceso no está disponible");
        }
        JWTClaimsSet claims;
        try {
            claims = procesador(proveedor, c).process(idToken, null);
        } catch (Exception e) {
            throw new UnauthorizedException("No se pudo verificar su cuenta. Intente de nuevo.");
        }
        if (!c.emisores().contains(claims.getIssuer())
                || claims.getAudience() == null || !claims.getAudience().contains(c.clientId())
                || claims.getExpirationTime() == null || claims.getExpirationTime().toInstant().isBefore(Instant.now())) {
            throw new UnauthorizedException("No se pudo verificar su cuenta. Intente de nuevo.");
        }
        Object email = claims.getClaim("email");
        Object verificado = claims.getClaim("email_verified");
        if (!(email instanceof String correo) || correo.isBlank()
                || !(Boolean.TRUE.equals(verificado) || "true".equals(verificado))) {
            throw new UnauthorizedException("Su cuenta no tiene un correo verificado");
        }
        Object nombre = claims.getClaim("name");
        String n = nombre instanceof String s && !s.isBlank() ? s.trim()
                : nombreSugerido != null && !nombreSugerido.isBlank() ? nombreSugerido.trim() : null;
        return new Identidad(proveedor, correo.trim().toLowerCase(Locale.ROOT), n);
    }

    private DefaultJWTProcessor<SecurityContext> procesador(Proveedor p, Config c) {
        return procesadores.computeIfAbsent(p, x -> {
            try {
                JWKSource<SecurityContext> llaves = JWKSourceBuilder.create(URI.create(c.jwks()).toURL()).build();
                DefaultJWTProcessor<SecurityContext> proc = new DefaultJWTProcessor<>();
                proc.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, llaves));
                return proc;
            } catch (MalformedURLException e) {
                throw new IllegalStateException(e);
            }
        });
    }
}
