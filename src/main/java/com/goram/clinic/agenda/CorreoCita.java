package com.goram.clinic.agenda;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.web.util.HtmlUtils;

/** Correos de la agenda en linea: sencillos, legibles en el telefono, un solo boton. */
final class CorreoCita {

    private static final Locale ES_SV = Locale.of("es", "SV");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES_SV);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", ES_SV);

    private CorreoCita() {
    }

    static String dia(Instant instante, java.time.ZoneId zona) {
        String d = instante.atZone(zona).format(DIA);
        return Character.toUpperCase(d.charAt(0)) + d.substring(1);
    }

    static String hora(Instant instante, java.time.ZoneId zona) {
        return instante.atZone(zona).format(HORA);
    }

    static String esc(String texto) {
        return texto == null ? "" : HtmlUtils.htmlEscape(texto);
    }

    static String fila(String etiqueta, String valor) {
        if (valor == null || valor.isBlank()) {
            return "";
        }
        return "<tr><td style=\"padding:6px 0;color:#64748b;font-size:13px;width:110px;vertical-align:top\">" + esc(etiqueta)
                + "</td><td style=\"padding:6px 0;color:#0f172a;font-size:15px;font-weight:600\">" + esc(valor) + "</td></tr>";
    }

    static String boton(String texto, String enlace) {
        return "<p style=\"margin:24px 0 8px\"><a href=\"" + esc(enlace) + "\" style=\"display:inline-block;background:#1e3a5f;color:#ffffff;"
                + "text-decoration:none;font-weight:600;font-size:15px;padding:13px 22px;border-radius:10px\">" + esc(texto) + "</a></p>";
    }

    /** Arma el correo: saludo, parrafo, tabla de datos y (opcional) boton. */
    static String armar(String clinica, String saludo, String parrafoHtml, String filasHtml, String botonHtml, String pieHtml) {
        return "<div style=\"font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;max-width:520px;margin:0 auto;padding:8px 4px;color:#0f172a\">"
                + "<p style=\"font-size:12px;letter-spacing:.08em;text-transform:uppercase;color:#64748b;margin:0 0 16px\">" + esc(clinica) + "</p>"
                + "<p style=\"font-size:16px;margin:0 0 8px\">" + esc(saludo) + "</p>"
                + "<p style=\"font-size:15px;line-height:1.55;margin:0 0 16px;color:#334155\">" + parrafoHtml + "</p>"
                + "<table style=\"border-collapse:collapse;width:100%;border-top:1px solid #e2e8f0;border-bottom:1px solid #e2e8f0;margin:4px 0\">"
                + filasHtml + "</table>"
                + (botonHtml == null ? "" : botonHtml)
                + (pieHtml == null ? "" : "<p style=\"font-size:13px;line-height:1.5;color:#64748b;margin:16px 0 0\">" + pieHtml + "</p>")
                + "<p style=\"font-size:11px;color:#94a3b8;margin:28px 0 0\">Enviado por GoRam Clinic a nombre de " + esc(clinica) + ".</p>"
                + "</div>";
    }
}
