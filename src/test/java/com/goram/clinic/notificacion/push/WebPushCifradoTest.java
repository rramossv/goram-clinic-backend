package com.goram.clinic.notificacion.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECPrivateKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class WebPushCifradoTest {

    private static byte[] b(String b64url) {
        return WebPushCifrado.desdeB64url(b64url);
    }

    // RFC 8291, Apendice A: vector oficial de cifrado
    @Test
    void coincideConElVectorDelRfc8291() throws Exception {
        byte[] uaPublic = b("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] auth = b("BTBZMqHH6r4Tts7J_aSIgg");
        byte[] salt = b("DGv6ra1nlYgDCS1FRnbzlw");
        byte[] asPrivado = b("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        ECPublicKey asPublica = WebPushCifrado.desdeCrudo(b("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"));
        PrivateKey privada = KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, asPrivado), asPublica.getParams()));

        byte[] cuerpo = WebPushCifrado.cifrar("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                uaPublic, auth, new KeyPair(asPublica, privada), salt);

        assertThat(WebPushCifrado.b64url(cuerpo)).isEqualTo(
                "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    // El navegador (lado receptor) descifra lo que el servidor cifro.
    @Test
    void elNavegadorPuedeDescifrarElMensaje() throws Exception {
        KeyPair navegador = WebPushCifrado.nuevoParP256();
        byte[] uaPublic = WebPushCifrado.crudo((ECPublicKey) navegador.getPublic());
        byte[] auth = WebPushCifrado.aleatorio(16);
        String json = "{\"title\":\"En 15 min: Ana Martínez\",\"body\":\"Control de presión\"}";

        byte[] cuerpo = WebPushCifrado.cifrar(json.getBytes(StandardCharsets.UTF_8), uaPublic, auth);

        ByteBuffer buffer = ByteBuffer.wrap(cuerpo);
        byte[] salt = new byte[16];
        buffer.get(salt);
        assertThat(buffer.getInt()).isEqualTo(4096);
        byte[] asPublic = new byte[buffer.get()];
        buffer.get(asPublic);
        byte[] cifrado = new byte[buffer.remaining()];
        buffer.get(cifrado);

        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(navegador.getPrivate());
        ka.doPhase(WebPushCifrado.desdeCrudo(asPublic), true);
        byte[] ecdh = ka.generateSecret();
        byte[] prkKey = WebPushCifrado.hmac(auth, ecdh);
        byte[] ikm = WebPushCifrado.hmac(prkKey, WebPushCifrado.concatenar("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, asPublic, new byte[] {1}));
        byte[] prk = WebPushCifrado.hmac(salt, ikm);
        byte[] cek = Arrays.copyOf(WebPushCifrado.hmac(prk, "Content-Encoding: aes128gcm\0\1".getBytes(StandardCharsets.US_ASCII)), 16);
        byte[] nonce = Arrays.copyOf(WebPushCifrado.hmac(prk, "Content-Encoding: nonce\0\1".getBytes(StandardCharsets.US_ASCII)), 12);
        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] plano = aes.doFinal(cifrado);

        assertThat(plano[plano.length - 1]).isEqualTo((byte) 2);
        assertThat(new String(plano, 0, plano.length - 1, StandardCharsets.UTF_8)).isEqualTo(json);
    }

    @Test
    void elJwtVapidSeVerificaConLaClavePublica() throws Exception {
        KeyPair vapid = WebPushCifrado.nuevoParP256();
        String jwt = WebPushCifrado.jwtVapid("https://fcm.googleapis.com", "mailto:soporte@goram.sv", vapid.getPrivate(), 1_900_000_000L);
        assertThat(jwt.split("\\.")).hasSize(3);
        assertThat(WebPushCifrado.verificarJwt(jwt, vapid.getPublic())).isTrue();
    }
}
