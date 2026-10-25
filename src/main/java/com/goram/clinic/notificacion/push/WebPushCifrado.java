package com.goram.clinic.notificacion.push;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Web Push sin librerias externas, solo con la criptografia del JDK:
 * cifrado del mensaje segun RFC 8291 (aes128gcm) y firma VAPID segun RFC 8292
 * (JWT ES256). El navegador del medico descifra con sus propias claves.
 */
public final class WebPushCifrado {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64URL_DEC = Base64.getUrlDecoder();
    private static final int TAMANO_REGISTRO = 4096;

    private WebPushCifrado() {
    }

    public static KeyPair nuevoParP256() throws GeneralSecurityException {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
        return gen.generateKeyPair();
    }

    /** Punto sin comprimir de 65 bytes: 0x04 || X || Y. */
    public static byte[] crudo(ECPublicKey clave) {
        byte[] x = aTreintaYDos(clave.getW().getAffineX());
        byte[] y = aTreintaYDos(clave.getW().getAffineY());
        byte[] salida = new byte[65];
        salida[0] = 0x04;
        System.arraycopy(x, 0, salida, 1, 32);
        System.arraycopy(y, 0, salida, 33, 32);
        return salida;
    }

    public static ECPublicKey desdeCrudo(byte[] crudo) throws GeneralSecurityException {
        if (crudo.length != 65 || crudo[0] != 0x04) {
            throw new GeneralSecurityException("Clave publica P-256 invalida");
        }
        ECParameterSpec parametros = ((ECPublicKey) nuevoParP256().getPublic()).getParams();
        ECPoint punto = new ECPoint(new BigInteger(1, Arrays.copyOfRange(crudo, 1, 33)), new BigInteger(1, Arrays.copyOfRange(crudo, 33, 65)));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(punto, parametros));
    }

    private static byte[] aTreintaYDos(BigInteger valor) {
        byte[] bytes = valor.toByteArray();
        if (bytes.length == 32) {
            return bytes;
        }
        byte[] salida = new byte[32];
        if (bytes.length > 32) {
            System.arraycopy(bytes, bytes.length - 32, salida, 0, 32);
        } else {
            System.arraycopy(bytes, 0, salida, 32 - bytes.length, bytes.length);
        }
        return salida;
    }

    static byte[] hmac(byte[] clave, byte[]... partes) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(clave, "HmacSHA256"));
        for (byte[] parte : partes) {
            mac.update(parte);
        }
        return mac.doFinal();
    }

    static byte[] concatenar(byte[]... partes) {
        int total = 0;
        for (byte[] p : partes) {
            total += p.length;
        }
        ByteBuffer buffer = ByteBuffer.allocate(total);
        for (byte[] p : partes) {
            buffer.put(p);
        }
        return buffer.array();
    }

    /**
     * Cifra el mensaje para una suscripcion. Devuelve el cuerpo completo
     * (encabezado aes128gcm + texto cifrado) listo para enviar.
     */
    public static byte[] cifrar(byte[] mensaje, byte[] p256dhCliente, byte[] authCliente) throws GeneralSecurityException {
        return cifrar(mensaje, p256dhCliente, authCliente, nuevoParP256(), aleatorio(16));
    }

    static byte[] cifrar(byte[] mensaje, byte[] p256dhCliente, byte[] authCliente, KeyPair efimero, byte[] salt) throws GeneralSecurityException {
        byte[] publicaServidor = crudo((ECPublicKey) efimero.getPublic());

        KeyAgreement acuerdo = KeyAgreement.getInstance("ECDH");
        acuerdo.init(efimero.getPrivate());
        acuerdo.doPhase(desdeCrudo(p256dhCliente), true);
        byte[] secretoEcdh = acuerdo.generateSecret();

        // HKDF: primero mezcla el secreto de autenticacion del navegador
        byte[] prkClave = hmac(authCliente, secretoEcdh);
        byte[] infoClave = concatenar("WebPush: info".getBytes(StandardCharsets.US_ASCII), new byte[] {0}, p256dhCliente, publicaServidor);
        byte[] ikm = hmac(prkClave, infoClave, new byte[] {1});

        byte[] prk = hmac(salt, ikm);
        byte[] cek = Arrays.copyOf(hmac(prk, "Content-Encoding: aes128gcm".getBytes(StandardCharsets.US_ASCII), new byte[] {0, 1}), 16);
        byte[] nonce = Arrays.copyOf(hmac(prk, "Content-Encoding: nonce".getBytes(StandardCharsets.US_ASCII), new byte[] {0, 1}), 12);

        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        // 0x02 = delimitador del ultimo (y unico) registro
        byte[] cifrado = aes.doFinal(concatenar(mensaje, new byte[] {2}));

        ByteBuffer encabezado = ByteBuffer.allocate(16 + 4 + 1 + 65);
        encabezado.put(salt).putInt(TAMANO_REGISTRO).put((byte) 65).put(publicaServidor);
        return concatenar(encabezado.array(), cifrado);
    }

    /** JWT VAPID firmado con ES256 para el origen del servicio push. */
    public static String jwtVapid(String audiencia, String sujeto, PrivateKey privada, long expiraEpochSegundos) throws GeneralSecurityException {
        String cabecera = B64URL.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String cuerpo = B64URL.encodeToString(("{\"aud\":\"" + audiencia + "\",\"exp\":" + expiraEpochSegundos + ",\"sub\":\"" + sujeto + "\"}")
                .getBytes(StandardCharsets.UTF_8));
        Signature firma = Signature.getInstance("SHA256withECDSAinP1363Format");
        firma.initSign(privada);
        firma.update((cabecera + "." + cuerpo).getBytes(StandardCharsets.US_ASCII));
        return cabecera + "." + cuerpo + "." + B64URL.encodeToString(firma.sign());
    }

    public static boolean verificarJwt(String jwt, PublicKey publica) throws GeneralSecurityException {
        String[] partes = jwt.split("\\.");
        Signature firma = Signature.getInstance("SHA256withECDSAinP1363Format");
        firma.initVerify(publica);
        firma.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        return firma.verify(B64URL_DEC.decode(partes[2]));
    }

    public static byte[] aleatorio(int bytes) {
        byte[] salida = new byte[bytes];
        RANDOM.nextBytes(salida);
        return salida;
    }

    public static String b64url(byte[] datos) {
        return B64URL.encodeToString(datos);
    }

    /** Las claves del navegador llegan en base64url, a veces con relleno. */
    public static byte[] desdeB64url(String texto) {
        return B64URL_DEC.decode(texto.replace('+', '-').replace('/', '_').replace("=", ""));
    }
}
