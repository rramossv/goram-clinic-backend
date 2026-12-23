package com.goram.clinic.embudo;

import com.goram.clinic.notificacion.EmailSender;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Correo al dueno de GoRam por cada clinica nueva, para escribirle el mismo dia. */
@Slf4j
@Component
public class AvisoNuevoRegistro {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", new Locale("es"))
            .withZone(ZoneId.of("America/El_Salvador"));

    private final EmailSender emailSender;
    private final String destino;

    public AvisoNuevoRegistro(EmailSender emailSender, @Value("${avisos.registros:}") String destino) {
        this.emailSender = emailSender;
        this.destino = destino;
    }

    public record Datos(String nombre, String clinica, String email, String telefono, String pais, String plan,
                        boolean prueba, String origen, String dispositivo) {
    }

    @Async
    public void avisar(Datos d) {
        if (destino == null || destino.isBlank()) {
            return;
        }
        try {
            String asunto = (d.prueba() ? "Nueva prueba gratis: " : "Nuevo registro: ") + d.nombre();
            emailSender.enviar(destino, asunto, cuerpo(d));
        } catch (RuntimeException e) {
            log.error("No se pudo avisar el registro nuevo", e);
        }
    }

    static String enlaceWhatsapp(String telefono, String pais, String nombre) {
        if (telefono == null) {
            return null;
        }
        String digitos = telefono.replaceAll("\\D", "");
        if ("SV".equals(pais) && digitos.length() == 8) {
            digitos = "503" + digitos;
        }
        String texto = "Hola " + nombre + ", le saluda el equipo de GR Clinic. Vimos que empezó su prueba gratis; "
                + "¿le ayudamos a dejar listo su consultorio?";
        return "https://wa.me/" + digitos + "?text=" + URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String fila(String etiqueta, String valor) {
        return "<tr><td style=\"padding:4px 12px 4px 0;color:#5b6b75\">" + etiqueta + "</td><td style=\"padding:4px 0\"><b>"
                + HtmlUtils.htmlEscape(valor == null || valor.isBlank() ? "—" : valor) + "</b></td></tr>";
    }

    private static String cuerpo(Datos d) {
        String wa = enlaceWhatsapp(d.telefono(), d.pais(), d.nombre());
        return "<div style=\"font-family:Arial,sans-serif;font-size:15px;color:#081f2a\">"
                + "<p>" + (d.prueba() ? "Alguien empezó la <b>prueba de 7 días</b>." : "Se registró una clínica nueva.") + "</p>"
                + "<table>"
                + fila("Nombre", d.nombre())
                + fila("Consultorio", d.clinica())
                + fila("WhatsApp", d.telefono())
                + fila("Correo", d.email())
                + fila("Plan", d.plan())
                + fila("Vino de", d.origen())
                + fila("Dispositivo", d.dispositivo())
                + fila("Fecha", FECHA.format(Instant.now()))
                + "</table>"
                + (wa == null ? "" : "<p style=\"margin-top:18px\"><a href=\"" + HtmlUtils.htmlEscape(wa)
                + "\" style=\"background:#076961;color:#fff;padding:10px 18px;border-radius:8px;text-decoration:none\">"
                + "Escribirle por WhatsApp</a></p>")
                + "</div>";
    }
}
