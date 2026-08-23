package com.goram.clinic.notificacion;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

// Unica implementacion de EmailSender: si no hay credenciales de Gmail
// configuradas (spring.mail.username vacio), simula el envio con un log --
// el resto del sistema no cambia ni una linea cuando se agregue la cuenta
// real. Mismo patron que ProcesadorPagoSimulado / EmisorDTE mientras no hay
// credenciales de esas integraciones.
//
// Usa un Gmail normal via SMTP (smtp.gmail.com:587) en vez de un proveedor
// transaccional (Resend, SendGrid, etc.) por decision explicita: gratis,
// sin verificar dominio propio, y entrega de verdad a cualquier bandeja
// desde el primer envio -- a costa de un limite de ~500 correos/dia de
// Gmail, mas que suficiente para recordatorios de una clinica chica.
@Component
@Slf4j
@RequiredArgsConstructor
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender javaMailSender;

    @Value("${spring.mail.username:}")
    private String remitente;

    @Value("${recordatorios.nombre-remitente:GoRam Clinic}")
    private String nombreRemitente;

    @Override
    public void enviar(String destinatario, String asunto, String cuerpoHtml) {
        if (remitente == null || remitente.isBlank()) {
            log.info("EMAIL SIMULADO (falta configurar GMAIL_USERNAME/GMAIL_APP_PASSWORD) para={} asunto={}",
                    destinatario, asunto);
            return;
        }

        try {
            MimeMessage mensaje = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, "UTF-8");
            helper.setFrom(remitente, nombreRemitente);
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
