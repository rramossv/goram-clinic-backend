package com.goram.clinic.auth;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private static final Duration VALIDEZ_TOKEN = Duration.ofHours(1);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;

    @Value("${frontend.url:http://localhost:5173}")
    private String frontendUrl;

    // No revela si el email existe o no -- el controller responde 204 en
    // ambos casos, para no dejar enumerar cuentas registradas.
    @Transactional
    public void solicitar(String email) {
        usuarioRepository.findByEmail(email).ifPresent(usuario -> {
            String token = generarToken();
            usuario.setPasswordResetToken(token);
            usuario.setPasswordResetExpiraEn(Instant.now().plus(VALIDEZ_TOKEN));
            usuarioRepository.save(usuario);

            String enlace = frontendUrl + "/restablecer-password?token=" + token;
            String cuerpo = """
                    <p>Hola %s,</p>
                    <p>Recibimos una solicitud para restablecer su contraseña en GoRam Clinic.</p>
                    <p><a href="%s">Hace click aqui para elegir una nueva contrasena</a></p>
                    <p>Este enlace vence en 1 hora. Si no pediste esto, podes ignorar este correo.</p>
                    """.formatted(usuario.getNombre(), enlace);
            emailSender.enviar(usuario.getEmail(), "Restablecer su contraseña de GoRam Clinic", cuerpo);
        });
    }

    @Transactional
    public void restablecer(String token, String passwordNueva) {
        Usuario usuario = usuarioRepository.findByPasswordResetToken(token)
                .orElseThrow(() -> new BadRequestException("El enlace no es válido o ya fue usado"));

        if (usuario.getPasswordResetExpiraEn() == null || usuario.getPasswordResetExpiraEn().isBefore(Instant.now())) {
            throw new BadRequestException("El enlace expiro, solicita uno nuevo");
        }

        usuario.setPasswordHash(passwordEncoder.encode(passwordNueva));
        usuario.setPasswordResetToken(null);
        usuario.setPasswordResetExpiraEn(null);
        usuarioRepository.save(usuario);
    }

    private String generarToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
