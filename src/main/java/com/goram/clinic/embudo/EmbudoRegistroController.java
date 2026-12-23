package com.goram.clinic.embudo;

import com.goram.clinic.meta.MetaConversionsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Publico: el formulario de registro avisa en que paso va (sin datos personales). */
@RestController
@RequiredArgsConstructor
public class EmbudoRegistroController {

    private final EmbudoRegistroService embudo;

    public record PasoRequest(@NotBlank @Size(max = 20) String paso, @Size(max = 64) String intento,
                              @Size(max = 40) String tipoError, @Size(max = 40) String campo,
                              @Size(max = 500) String origen, Boolean prueba) {
    }

    @PostMapping("/api/v1/publico/registro-eventos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void paso(@Valid @RequestBody PasoRequest r, HttpServletRequest http) {
        if (!EmbudoRegistroService.PASOS_NAVEGADOR.contains(r.paso())
                || !embudo.permitir(MetaConversionsService.ipDe(http))) {
            return;
        }
        embudo.anotar(new EmbudoRegistroService.Evento(r.paso(), r.intento(), r.tipoError(), r.campo(), r.origen(),
                http.getHeader("User-Agent"), Boolean.TRUE.equals(r.prueba()), null));
    }
}
