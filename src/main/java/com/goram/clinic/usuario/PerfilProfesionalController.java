package com.goram.clinic.usuario;

import com.goram.clinic.common.ImagenDataUrl;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.security.JwtPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Cada medico edita solo su propio membrete; cualquier usuario de la clinica
// puede leer el de un medico (la recepcion imprime constancias a su nombre).
// RLS de usuarios ya limita la lectura a la clinica del token.
@RestController
@RequestMapping("/api/v1/usuarios")
@RequiredArgsConstructor
public class PerfilProfesionalController {

    private final UsuarioRepository usuarioRepository;

    @GetMapping("/me/perfil-profesional")
    @Transactional(readOnly = true)
    public PerfilProfesionalResponse miPerfil(@AuthenticationPrincipal JwtPrincipal principal) {
        return PerfilProfesionalResponse.from(buscar(principal.usuarioId()));
    }

    @PutMapping("/me/perfil-profesional")
    @Transactional
    public PerfilProfesionalResponse actualizarMiPerfil(@Valid @RequestBody PerfilProfesionalRequest request,
                                                        @AuthenticationPrincipal JwtPrincipal principal) {
        Usuario usuario = buscar(principal.usuarioId());
        usuario.setEspecialidad(texto(request.especialidad()));
        usuario.setJvpm(texto(request.jvpm()));
        usuario.setInstitucionTitulo(texto(request.institucionTitulo()));
        usuario.setCedulaEspecialidad(texto(request.cedulaEspecialidad()));
        usuario.setFirmaImagen(ImagenDataUrl.validar(request.firmaImagen(), "la firma"));
        usuario.setSelloImagen(ImagenDataUrl.validar(request.selloImagen(), "el sello"));
        return PerfilProfesionalResponse.from(usuarioRepository.save(usuario));
    }

    @GetMapping("/{id}/perfil-profesional")
    @Transactional(readOnly = true)
    public PerfilProfesionalResponse perfilDe(@PathVariable UUID id) {
        return PerfilProfesionalResponse.from(buscar(id));
    }

    private Usuario buscar(UUID id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + id));
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
