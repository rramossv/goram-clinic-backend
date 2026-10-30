package com.goram.clinic.consulta.escriba;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.paciente.Paciente;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Period;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ordena con IA lo que se hablo en la consulta (dictado o conversacion
 * transcrita) en los campos de la nota clinica. El medico revisa y decide que
 * aplicar: la IA propone, no guarda nada por su cuenta.
 */
@Service
@Slf4j
public class EscribaClinicoService {

    public static class IaNoDisponibleException extends RuntimeException {
        public IaNoDisponibleException(String mensaje) {
            super(mensaje);
        }
    }

    static final String INSTRUCCIONES = """
            Usted es el asistente de documentacion clinica de un medico en El Salvador. Recibe la transcripcion de una consulta \
            (puede ser el medico dictando, o la conversacion entre medico y paciente, con errores del reconocimiento de voz) \
            y la ordena en los campos de la nota clinica.

            Reglas:
            - Use solo lo que esta en la transcripcion. No invente sintomas, hallazgos, diagnosticos, medicamentos ni signos vitales. \
            Lo que no se menciono va como "" o lista vacia.
            - Diagnosticos y medicamentos: solo los que el MEDICO expreso o indico. Lo que el paciente supone o pregunta no es diagnostico.
            - Codigo CIE-10 solo si la correspondencia es clara; si hay duda, deje el codigo en "".
            - Signos vitales: solo numeros dichos expresamente ("presion 120 sobre 80" -> 120 y 80). Temperatura en grados Celsius, peso en kg, talla en cm.
            - Redacte en espanol clinico, conciso, en tercera persona ("Paciente refiere..."). Corrija errores evidentes del reconocimiento de voz \
            (ej. "levo tiroxina" -> "levotiroxina") sin cambiar el sentido.
            - Si el paciente menciona una alergia y se indica un medicamento relacionado, o una dosis parece fuera de lo habitual, \
            agreguelo en advertencias para que el medico lo revise. No de recomendaciones de tratamiento propias.
            """;

    private final CitaRepository citaRepository;
    private final AnthropicClient claude;
    private final String modelo;

    public EscribaClinicoService(CitaRepository citaRepository,
                                 @Value("${asistente.anthropic-api-key:}") String apiKey,
                                 @Value("${escriba.modelo:claude-opus-5-5}") String modelo) {
        this(citaRepository, apiKey, modelo, "");
    }

    @org.springframework.beans.factory.annotation.Autowired
    public EscribaClinicoService(CitaRepository citaRepository,
                                 @Value("${asistente.anthropic-api-key:}") String apiKey,
                                 @Value("${escriba.modelo:claude-opus-5-5}") String modelo,
                                 // solo para pruebas locales contra un servidor que imita la API
                                 @Value("${escriba.base-url:}") String baseUrl) {
        this.citaRepository = citaRepository;
        this.modelo = modelo;
        if (apiKey == null || apiKey.isBlank()) {
            this.claude = null;
        } else {
            var builder = AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(Duration.ofSeconds(90)).maxRetries(2);
            if (baseUrl != null && !baseUrl.isBlank()) builder.baseUrl(baseUrl);
            this.claude = builder.build();
        }
        log.info("Dictado clinico con IA: {}", claude == null ? "desactivado (sin ANTHROPIC_API_KEY)" : "Claude " + modelo);
    }

    public boolean disponible() {
        return claude != null;
    }

    @Transactional(readOnly = true)
    public NotaClinicaIa ordenar(UUID citaId, String transcripcion) {
        if (claude == null) {
            throw new IaNoDisponibleException("El dictado con IA todavía no está activado en este sistema.");
        }
        Cita cita = citaRepository.findById(citaId).orElseThrow(() -> new NotFoundException("Cita no encontrada: " + citaId));
        // solo edad y sexo: ayudan a interpretar sin enviar la identidad del paciente
        String contexto = contexto(cita.getPaciente());

        StructuredMessageCreateParams<NotaClinicaIa> params = MessageCreateParams.builder()
                .model(modelo)
                .maxTokens(16000L)
                .system(INSTRUCCIONES)
                .outputConfig(NotaClinicaIa.class)
                .addUserMessage(contexto + "\n\nTranscripcion de la consulta:\n<transcripcion>\n" + transcripcion.trim() + "\n</transcripcion>")
                .build();
        try {
            var respuesta = claude.messages().create(params);
            Optional<NotaClinicaIa> nota = respuesta.content().stream()
                    .flatMap(b -> b.text().stream())
                    .map(t -> t.text())
                    .findFirst();
            return nota.orElseThrow(() -> new IaNoDisponibleException("La IA no devolvió una nota. Intente de nuevo."));
        } catch (RateLimitException e) {
            log.warn("Dictado clinico: limite de la API de Claude");
            throw new IaNoDisponibleException("Hay mucha demanda en este momento. Espere un minuto e intente de nuevo.");
        } catch (AnthropicServiceException e) {
            log.warn("Dictado clinico: la API respondio {} ({})", e.statusCode(), e.errorType().orElse(null));
            throw new IaNoDisponibleException("No se pudo ordenar la consulta en este momento. Su texto sigue aquí; intente de nuevo.");
        } catch (IaNoDisponibleException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Dictado clinico: error al contactar a Claude ({})", e.getMessage());
            throw new IaNoDisponibleException("No se pudo conectar con el servicio de IA. Su texto sigue aquí; intente de nuevo.");
        }
    }

    static String contexto(Paciente p) {
        StringBuilder s = new StringBuilder("Datos del paciente: ");
        if (p.getFechaNacimiento() != null) {
            s.append(Period.between(p.getFechaNacimiento(), LocalDate.now()).getYears()).append(" anos");
        } else {
            s.append("edad no registrada");
        }
        if ("F".equals(p.getSexo())) s.append(", sexo femenino");
        else if ("M".equals(p.getSexo())) s.append(", sexo masculino");
        return s.append('.').toString();
    }
}
