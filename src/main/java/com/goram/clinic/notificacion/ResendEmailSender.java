package com.goram.clinic.notificacion;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Unica implementacion de EmailSender: si no hay RESEND_API_KEY configurada
// (todavia no hay cuenta en Resend), simula el envio con un log -- el resto
// del sistema (recordatorios, futuras notificaciones) no cambia ni una linea
// cuando se agregue la key real. Mismo patron que ProcesadorPagoSimulado /
// EmisorDTE simulado mientras no hay credenciales de esas integraciones.
@Component
@Slf4j
@RequiredArgsConstructor
public class ResendEmailSender implements EmailSender {

    private static final URI RESEND_API_URL = URI.create("https://api.resend.com/emails");

    private final ObjectMapper objectMapper;

    @Value("${resend.api-key:}")
    private String apiKey;

    @Value("${resend.from-email:GoRam Clinic <onboarding@resend.dev>}")
    private String fromEmail;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public void enviar(String destinatario, String asunto, String cuerpoHtml) {
        if (apiKey == null || apiKey.isBlank()) {
            log.info("EMAIL SIMULADO (falta RESEND_API_KEY) para={} asunto={}", destinatario, asunto);
            return;
        }

        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "from", fromEmail,
                    "to", destinatario,
                    "subject", asunto,
                    "html", cuerpoHtml));

            HttpRequest request = HttpRequest.newBuilder(RESEND_API_URL)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 400) {
                log.warn("Resend rechazo el envio a {} (status {}): {}", destinatario, response.statusCode(), response.body());
            } else {
                log.info("Email enviado via Resend a {} (asunto: {})", destinatario, asunto);
            }
        } catch (Exception ex) {
            log.warn("No se pudo enviar el email a {} via Resend: {}", destinatario, ex.getMessage());
        }
    }
}
