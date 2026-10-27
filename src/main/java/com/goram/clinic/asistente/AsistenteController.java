package com.goram.clinic.asistente;

import com.goram.clinic.common.BadRequestException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Publico (sin sesion): es el asistente de la pagina de inicio. Se limita por
// IP y por largo de conversacion para que nadie lo use como chat gratuito.
@RestController
@RequestMapping("/api/v1/publico/asistente")
@RequiredArgsConstructor
public class AsistenteController {

    private static final int MAX_POR_VENTANA = 40;
    private static final long VENTANA_SEGUNDOS = 15 * 60;

    private final AsistenteService asistenteService;
    private final Map<String, Deque<Instant>> uso = new ConcurrentHashMap<>();

    public record Mensaje(@Pattern(regexp = "usuario|asistente") String rol, @NotBlank @Size(max = 1200) String texto) {
    }

    public record Pregunta(@NotEmpty @Size(max = 24) List<@Valid Mensaje> mensajes) {
    }

    @PostMapping
    public ResponseEntity<AsistenteService.Respuesta> preguntar(@Valid @RequestBody Pregunta pregunta, HttpServletRequest request) {
        Mensaje ultimo = pregunta.mensajes().get(pregunta.mensajes().size() - 1);
        if (!"usuario".equals(ultimo.rol()) || ultimo.texto().length() > 500) {
            throw new BadRequestException("Escriba una pregunta de hasta 500 caracteres");
        }
        if (!permitido(ip(request))) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new AsistenteService.Respuesta(
                    "Hemos conversado bastante en poco tiempo. Tome un respiro y vuelva a escribirme en unos minutos.",
                    null, List.of(), "limite"));
        }
        List<AsistenteService.Turno> historial = pregunta.mensajes().stream()
                .map(m -> new AsistenteService.Turno(m.rol(), m.texto().trim()))
                .toList();
        return ResponseEntity.ok(asistenteService.responder(historial));
    }

    private boolean permitido(String ip) {
        Instant ahora = Instant.now();
        Deque<Instant> marcas = uso.computeIfAbsent(ip, k -> new ArrayDeque<>());
        synchronized (marcas) {
            while (!marcas.isEmpty() && marcas.peekFirst().isBefore(ahora.minusSeconds(VENTANA_SEGUNDOS))) {
                marcas.pollFirst();
            }
            if (marcas.size() >= MAX_POR_VENTANA) {
                return false;
            }
            marcas.addLast(ahora);
        }
        if (uso.size() > 10_000) {
            uso.entrySet().removeIf(e -> e.getValue().isEmpty());
        }
        return true;
    }

    private static String ip(HttpServletRequest request) {
        String reenviada = request.getHeader("X-Forwarded-For");
        return reenviada != null && !reenviada.isBlank() ? reenviada.split(",")[0].trim() : request.getRemoteAddr();
    }
}
