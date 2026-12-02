package com.goram.clinic.notificacion;

import jakarta.mail.internet.MimeMessage;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// Unica implementacion de EmailSender. Elige el camino segun lo configurado,
// sin que el resto del sistema cambie:
//  1. BREVO_API_KEY: API HTTP de Brevo (gratis hasta 300 correos/dia). Es el
//     camino de produccion: DigitalOcean bloquea la salida SMTP (puertos 25,
//     465 y 587) en sus servidores, asi que Gmail por SMTP no sale de ahi.
//  2. GMAIL_USERNAME + GMAIL_APP_PASSWORD: Gmail por SMTP (sirve en equipos
//     o servidores que no bloquean SMTP).
//  3. Nada: modo simulado, solo deja el aviso en el log.
// El remitente es GMAIL_USERNAME (o BREVO_REMITENTE si se define): en Brevo
// debe estar verificado como remitente.
@Component
@Slf4j
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender javaMailSender;
    private final String gmail;
    private final String brevoClave;
    private final String remitente;
    private final String nombreRemitente;
    private final String responderA;
    private final RestClient brevo;

    public SmtpEmailSender(JavaMailSender javaMailSender,
                           @Value("${spring.mail.username:}") String gmail,
                           @Value("${brevo.api-key:}") String brevoClave,
                           @Value("${brevo.remitente:}") String brevoRemitente,
                           @Value("${brevo.url:https://api.brevo.com}") String brevoUrl,
                           @Value("${brevo.responder-a:}") String responderA,
                           @Value("${recordatorios.nombre-remitente:GoRam Clinic}") String nombreRemitente) {
        this.javaMailSender = javaMailSender;
        this.gmail = gmail == null ? "" : gmail.trim();
        this.brevoClave = brevoClave == null ? "" : brevoClave.trim();
        this.remitente = brevoRemitente != null && !brevoRemitente.isBlank() ? brevoRemitente.trim() : this.gmail;
        this.nombreRemitente = nombreRemitente;
        this.responderA = responderA == null ? "" : responderA.trim();
        this.brevo = RestClient.builder()
                .baseUrl(brevoUrl)
                .requestFactory(new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()))
                .build();
    }

    @Override
    public void enviar(String destinatario, String asunto, String cuerpoHtml) {
        if (!brevoClave.isEmpty() && !remitente.isEmpty()) {
            enviarPorBrevo(destinatario, asunto, cuerpoHtml);
        } else if (!gmail.isEmpty()) {
            enviarPorGmail(destinatario, asunto, cuerpoHtml);
        } else {
            log.info("EMAIL SIMULADO (falta configurar BREVO_API_KEY o GMAIL_USERNAME/GMAIL_APP_PASSWORD) para={} asunto={}",
                    destinatario, asunto);
        }
    }

    private void enviarPorBrevo(String destinatario, String asunto, String cuerpoHtml) {
        try {
            brevo.post().uri("/v3/smtp/email")
                    .header("api-key", brevoClave)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "sender", Map.of("name", nombreRemitente, "email", remitente),
                            // si el paciente o el doctor responde, le llega a soporte
                            "replyTo", Map.of("name", nombreRemitente, "email", responderA.isEmpty() ? remitente : responderA),
                            "to", List.of(Map.of("email", destinatario)),
                            "subject", asunto,
                            "htmlContent", cuerpoHtml))
                    .retrieve()
                    .toBodilessEntity();
            log.info("Email enviado via Brevo a {} (asunto: {})", destinatario, asunto);
        } catch (Exception ex) {
            log.warn("No se pudo enviar el email a {} via Brevo: {}", destinatario, ex.getMessage());
        }
    }

    private void enviarPorGmail(String destinatario, String asunto, String cuerpoHtml) {
        try {
            MimeMessage mensaje = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, "UTF-8");
            helper.setFrom(gmail, nombreRemitente);
            helper.setTo(destinatario);
            helper.setSubject(asunto);
            helper.setText(cuerpoHtml, true);
            javaMailSender.send(mensaje);
            log.info("Email enviado via Gmail a {} (asunto: {})", destinatario, asunto);
        } catch (Exception ex) {
            log.warn("No se pudo enviar el email a {} via Gmail: {}", destinatario, ex.getMessage());
        }
    }
}
