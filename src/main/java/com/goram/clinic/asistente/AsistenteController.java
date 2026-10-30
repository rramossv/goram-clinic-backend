package com.goram.clinic.asistente;

import com.goram.clinic.common.BadRequestException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Ayuda dentro del sistema: solo con sesion. Se limita por usuario y por largo
// de conversacion.
@RestController
@RequestMapping("/api/v1/asistente")
@RequiredArgsConstructor
public class AsistenteController {

    private final AsistenteService asistenteService;
    private final LimiteAsistente limite;

    public record Mensaje(@Pattern(regexp = "usuario|asistente") String rol, @NotBlank @Size(max = 1200) String texto) {
    }

    public record Pregunta(@NotEmpty @Size(max = 24) List<@Valid Mensaje> mensajes) {
    }

    @PostMapping
    public ResponseEntity<AsistenteService.Respuesta> preguntar(@Valid @RequestBody Pregunta pregunta, Principal usuario) {
        Mensaje ultimo = pregunta.mensajes().get(pregunta.mensajes().size() - 1);
        if (!"usuario".equals(ultimo.rol()) || ultimo.texto().length() > 500) {
            throw new BadRequestException("Escriba una pregunta de hasta 500 caracteres");
        }
        if (!limite.permitido(usuario.getName())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new AsistenteService.Respuesta(
                    "Hemos conversado bastante en poco tiempo. Vuelva a escribirme en unos minutos.",
                    null, List.of(), "limite"));
        }
        List<AsistenteService.Turno> historial = pregunta.mensajes().stream()
                .map(m -> new AsistenteService.Turno(m.rol(), m.texto().trim()))
                .toList();
        return ResponseEntity.ok(asistenteService.responder(historial));
    }
}
