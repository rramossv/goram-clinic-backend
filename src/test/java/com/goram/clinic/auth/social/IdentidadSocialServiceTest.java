package com.goram.clinic.auth.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goram.clinic.auth.social.IdentidadSocialService.Proveedor;
import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.UnauthorizedException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.util.Date;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class IdentidadSocialServiceTest {

    static RSAKey llave;
    static RSAKey otraLlave;
    static IdentidadSocialService servicio;

    @BeforeAll
    static void preparar() throws Exception {
        llave = new RSAKeyGenerator(2048).keyID("k1").generate();
        otraLlave = new RSAKeyGenerator(2048).keyID("k1").generate();
        servicio = new IdentidadSocialService("cliente-google", "", new ImmutableJWKSet<>(new JWKSet(llave.toPublicJWK())));
    }

    static String token(RSAKey firma, String iss, String aud, Object verificado, long segundos) throws Exception {
        JWTClaimsSet c = new JWTClaimsSet.Builder()
                .issuer(iss).audience(aud).subject("123")
                .expirationTime(new Date(System.currentTimeMillis() + segundos * 1000))
                .claim("email", "Dra.Lopez@Gmail.com").claim("email_verified", verificado).claim("name", "Dra. López")
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k1").build(), c);
        jwt.sign(new RSASSASigner(firma));
        return jwt.serialize();
    }

    @Test
    void aceptaTokenValidoYNormalizaElCorreo() throws Exception {
        var id = servicio.verificar(Proveedor.GOOGLE, token(llave, "https://accounts.google.com", "cliente-google", true, 600), null);
        assertThat(id.email()).isEqualTo("dra.lopez@gmail.com");
        assertThat(id.nombre()).isEqualTo("Dra. López");
    }

    @Test
    void rechazaFirmaAjenaAudienciaEmisorCorreoSinVerificarYVencido() throws Exception {
        assertThatThrownBy(() -> servicio.verificar(Proveedor.GOOGLE, token(otraLlave, "https://accounts.google.com", "cliente-google", true, 600), null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> servicio.verificar(Proveedor.GOOGLE, token(llave, "https://accounts.google.com", "otra-app", true, 600), null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> servicio.verificar(Proveedor.GOOGLE, token(llave, "https://evil.example", "cliente-google", true, 600), null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> servicio.verificar(Proveedor.GOOGLE, token(llave, "https://accounts.google.com", "cliente-google", false, 600), null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> servicio.verificar(Proveedor.GOOGLE, token(llave, "https://accounts.google.com", "cliente-google", true, -600), null))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void proveedorSinConfigurarEstaApagado() throws Exception {
        assertThat(servicio.clientId(Proveedor.APPLE)).isNull();
        assertThatThrownBy(() -> servicio.verificar(Proveedor.APPLE, token(llave, "https://appleid.apple.com", "x", "true", 600), null))
                .isInstanceOf(BadRequestException.class);
    }
}
