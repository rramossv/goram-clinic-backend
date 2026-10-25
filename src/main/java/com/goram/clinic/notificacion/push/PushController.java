package com.goram.clinic.notificacion.push;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PushController {

    private final ClavesVapid claves;
    private final PushSuscripcionRepository suscripciones;
    private final PushService pushService;
    private final UsuarioRepository usuarioRepository;
    private final TenantRepository tenantRepository;

    public record Claves(@NotBlank String p256dh, @NotBlank String auth) {
    }

    public record SuscripcionRequest(@NotBlank @Size(max = 2000) String endpoint, @NotNull @Valid Claves keys, @Size(max = 200) String dispositivo) {
    }

    public record BajaRequest(@NotBlank String endpoint) {
    }

    public record Preferencias(@Min(0) @Max(120) short avisoCitaMinutos, boolean avisoLlegada, boolean resumenDiario, long dispositivos) {
    }

    public record ClavePublica(String clave) {
    }

    @GetMapping("/push/clave-publica")
    public ResponseEntity<ClavePublica> clavePublica() {
        return claves.listas() ? ResponseEntity.ok(new ClavePublica(claves.publica())) : ResponseEntity.status(503).build();
    }

    // Idempotente: el mismo navegador puede volver a suscribirse sin duplicarse.
    @PostMapping("/push/suscripciones")
    @Transactional
    public ResponseEntity<Void> suscribir(@Valid @RequestBody SuscripcionRequest request, @AuthenticationPrincipal JwtPrincipal principal) {
        if (!request.endpoint().startsWith("https://")) {
            throw new BadRequestException("La suscripción debe usar https");
        }
        Usuario usuario = usuarioRepository.getReferenceById(principal.usuarioId());
        PushSuscripcion s = suscripciones.findByEndpoint(request.endpoint()).orElseGet(() -> PushSuscripcion.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .endpoint(request.endpoint())
                .build());
        s.setUsuario(usuario);
        s.setP256dh(request.keys().p256dh());
        s.setAuth(request.keys().auth());
        s.setDispositivo(request.dispositivo());
        suscripciones.save(s);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/push/suscripciones")
    @Transactional
    public ResponseEntity<Void> darDeBaja(@Valid @RequestBody BajaRequest request) {
        suscripciones.findByEndpoint(request.endpoint()).ifPresent(suscripciones::delete);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/push/prueba")
    @Transactional(readOnly = true)
    public ResponseEntity<Integer> prueba(@AuthenticationPrincipal JwtPrincipal principal) {
        int enviados = pushService.enviarAUsuario(principal.usuarioId(), new PushService.Mensaje(
                "¡Listo! Los avisos funcionan",
                "Así te vamos a avisar de tu próxima cita y cuando un paciente llegue a sala de espera.",
                "/panel",
                "prueba"));
        if (enviados == 0) {
            throw new NotFoundException("Este usuario no tiene dispositivos con avisos activados");
        }
        return ResponseEntity.ok(enviados);
    }

    @GetMapping("/usuarios/me/notificaciones")
    @Transactional(readOnly = true)
    public Preferencias misPreferencias(@AuthenticationPrincipal JwtPrincipal principal) {
        Usuario u = usuarioRepository.findById(principal.usuarioId()).orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        return new Preferencias(u.getAvisoCitaMinutos(), u.isAvisoLlegada(), u.isResumenDiario(), suscripciones.countByUsuarioId(u.getId()));
    }

    @PutMapping("/usuarios/me/notificaciones")
    @Transactional
    public Preferencias guardarPreferencias(@Valid @RequestBody Preferencias request, @AuthenticationPrincipal JwtPrincipal principal) {
        UUID id = principal.usuarioId();
        Usuario u = usuarioRepository.findById(id).orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        u.setAvisoCitaMinutos(request.avisoCitaMinutos());
        u.setAvisoLlegada(request.avisoLlegada());
        u.setResumenDiario(request.resumenDiario());
        usuarioRepository.save(u);
        return new Preferencias(u.getAvisoCitaMinutos(), u.isAvisoLlegada(), u.isResumenDiario(), suscripciones.countByUsuarioId(id));
    }
}
