package com.goram.clinic.asistente;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.goram.clinic.asistente.ConocimientoAsistente.Tema;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.plan.PlanRepository;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Asistente de ayuda dentro del sistema. Con ANTHROPIC_API_KEY responde Claude
 * con los hechos de ConocimientoAsistente; sin clave (o si la API falla)
 * responde la guia local con las mismas respuestas preparadas. La pantalla
 * que acompana cada respuesta siempre sale del clasificador local.
 */
@Service
@Slf4j
public class AsistenteService {

    public record Turno(String rol, String texto) {
    }

    public record Respuesta(String respuesta, String pantalla, List<String> sugerencias, String origen) {
    }

    private static final Pattern PASO = Pattern.compile("Paso (\\d) de 5");

    private final PlanRepository planRepository;
    private final AnthropicClient claude;
    private final String modelo;

    public AsistenteService(PlanRepository planRepository,
                            @Value("${asistente.anthropic-api-key:}") String apiKey,
                            @Value("${asistente.modelo:claude-opus-5-5}") String modelo) {
        this.planRepository = planRepository;
        this.modelo = modelo;
        this.claude = apiKey == null || apiKey.isBlank()
                ? null
                : AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(Duration.ofSeconds(45)).maxRetries(1).build();
        log.info("Asistente de ayuda: {}", claude == null ? "guia local (sin ANTHROPIC_API_KEY)" : "Claude " + modelo);
    }

    @Transactional(readOnly = true)
    public Respuesta responder(List<Turno> historial) {
        List<Plan> planes = planRepository.findByActivoTrueOrderByPrecioMensualAsc();
        String pregunta = historial.get(historial.size() - 1).texto();
        String q = ConocimientoAsistente.normalizar(pregunta);

        // La guia paso a paso es un recorrido fijo: siempre local, con su pantalla exacta.
        Optional<Integer> pasoGuia = pasoDeGuia(q, historial);
        if (pasoGuia.isPresent()) {
            Tema paso = ConocimientoAsistente.GUIA.get(pasoGuia.get());
            return new Respuesta(paso.respuesta(), paso.pantalla(), paso.siguientes(), "guia");
        }

        Optional<Tema> tema = ConocimientoAsistente.clasificar(pregunta);
        String pantalla = tema.map(Tema::pantalla).orElse(null);
        List<String> sugerencias = tema.map(Tema::siguientes).orElse(ConocimientoAsistente.SUGERENCIAS_INICIALES);

        if (claude != null) {
            Optional<String> texto = preguntarAClaude(historial, planes);
            if (texto.isPresent()) {
                return new Respuesta(texto.get(), pantalla, sugerencias, "ia");
            }
        }
        return new Respuesta(respuestaLocal(tema, planes), pantalla, sugerencias, "guia");
    }

    private static Optional<Integer> pasoDeGuia(String q, List<Turno> historial) {
        boolean pideGuia = q.contains("ensen") || q.contains("como se usa") || q.contains("guia") || q.contains("tutorial")
                || q.contains("paso a paso") || q.contains("como funciona el sistema") || q.contains("como lo uso");
        if (pideGuia) {
            return Optional.of(0);
        }
        if (q.startsWith("siguiente") || q.equals("continuar") || q.equals("siga") || q.equals("dale")) {
            for (int i = historial.size() - 2; i >= 0; i--) {
                Turno t = historial.get(i);
                if ("asistente".equals(t.rol())) {
                    Matcher m = PASO.matcher(t.texto());
                    if (m.find()) {
                        int siguiente = Integer.parseInt(m.group(1));
                        return siguiente < ConocimientoAsistente.GUIA.size() ? Optional.of(siguiente) : Optional.empty();
                    }
                    break;
                }
            }
        }
        return Optional.empty();
    }

    private static String respuestaLocal(Optional<Tema> tema, List<Plan> planes) {
        if (tema.isEmpty()) {
            return """
                    Esa pregunta no la tengo preparada todavía. Le puedo explicar cómo agendar, registrar pacientes, hacer recetas y facturas, \
                    activar los avisos en el teléfono o enseñarle el sistema paso a paso. Si necesita a una persona, escríbanos a \
                    """ + ConocimientoAsistente.CONTACTO + ".";
        }
        return switch (tema.get().id()) {
            case "precios" -> ConocimientoAsistente.respuestaPrecios(planes);
            case "plan-conviene" -> ConocimientoAsistente.respuestaPlanConviene(planes);
            default -> tema.get().respuesta();
        };
    }

    private Optional<String> preguntarAClaude(List<Turno> historial, List<Plan> planes) {
        try {
            MessageCreateParams.Builder params = MessageCreateParams.builder()
                    .model(modelo)
                    .maxTokens(2048L)
                    .system(ConocimientoAsistente.promptSistema(planes))
                    // charla corta: poco razonamiento, respuesta rapida
                    .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                    // si un clasificador de seguridad declina, la API reintenta con el modelo recomendado
                    .addBeta("server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"));
            for (Turno t : historial) {
                if ("asistente".equals(t.rol())) {
                    params.addAssistantMessage(t.texto());
                } else {
                    params.addUserMessage(t.texto());
                }
            }
            BetaMessage respuesta = claude.beta().messages().create(params.build());
            if (respuesta.stopReason().filter(BetaStopReason.REFUSAL::equals).isPresent()) {
                return Optional.empty();
            }
            String texto = respuesta.content().stream()
                    .flatMap(b -> b.text().stream())
                    .map(t -> t.text())
                    .collect(Collectors.joining("\n"))
                    .trim();
            return texto.isEmpty() ? Optional.empty() : Optional.of(texto);
        } catch (RateLimitException e) {
            log.warn("Asistente: limite de la API de Claude, responde la guia local");
        } catch (AnthropicServiceException e) {
            log.warn("Asistente: la API de Claude respondio {} ({}), responde la guia local", e.statusCode(), e.errorType().orElse(null));
        } catch (RuntimeException e) {
            log.warn("Asistente: no se pudo contactar a Claude ({}), responde la guia local", e.getMessage());
        }
        return Optional.empty();
    }
}
