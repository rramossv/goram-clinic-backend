package com.goram.clinic.usuario;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioRepository usuarioRepository;

    // Sin WHERE tenant_id aqui a proposito: el aislamiento lo aplica la
    // politica RLS de la migracion V2, no el codigo de la aplicacion.
    @GetMapping
    public List<UsuarioResumen> listar() {
        return usuarioRepository.findAll().stream()
                .map(UsuarioResumen::from)
                .toList();
    }
}
