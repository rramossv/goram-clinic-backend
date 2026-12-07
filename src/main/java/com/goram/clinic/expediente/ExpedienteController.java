package com.goram.clinic.expediente;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.consulta.ConsultaService;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Expediente completo (NOM-004 en Mexico; opcional en los demas paises):
 * historia clinica y consentimientos informados. Datos de salud: la
 * recepcion no tiene acceso, igual que a las notas de consulta.
 */
@RestController
@RequestMapping("/api/v1/pacientes/{pacienteId}")
@RequiredArgsConstructor
public class ExpedienteController {

    private final HistoriaClinicaRepository historiaRepository;
    private final ConsentimientoRepository consentimientoRepository;
    private final PacienteRepository pacienteRepository;
    private final UsuarioRepository usuarioRepository;

    private Paciente paciente(UUID id) {
        return pacienteRepository.findById(id).orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + id));
    }

    private static String texto(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private HistoriaClinicaDatos datos(HistoriaClinica h) {
        String quien = h.getActualizadaPor() == null ? null
                : usuarioRepository.findById(h.getActualizadaPor()).map(Usuario::getNombre).orElse(null);
        return new HistoriaClinicaDatos(h.getHeredofamiliares(), h.getPersonalesPatologicos(), h.getPersonalesNoPatologicos(),
                h.getGinecoObstetricos(), h.getPadecimientoActual(), h.getInterrogatorioSistemas(), h.getExploracionFisica(),
                h.getEstudiosPrevios(), h.getDiagnosticos(), h.getPlanTratamiento(), h.getPronostico(), h.getActualizadaEn(), quien);
    }

    /** 204 si el paciente aun no tiene historia clinica. */
    @GetMapping("/historia-clinica")
    @Transactional(readOnly = true)
    public ResponseEntity<HistoriaClinicaDatos> historia(@PathVariable UUID pacienteId, @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        paciente(pacienteId);
        return historiaRepository.findByPacienteId(pacienteId)
                .map(h -> ResponseEntity.ok(datos(h)))
                .orElse(ResponseEntity.noContent().build());
    }

    @PutMapping("/historia-clinica")
    @Transactional
    public HistoriaClinicaDatos guardarHistoria(@PathVariable UUID pacienteId, @RequestBody HistoriaClinicaDatos d,
                                                @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        Paciente p = paciente(pacienteId);
        HistoriaClinica h = historiaRepository.findByPacienteId(pacienteId)
                .orElseGet(() -> HistoriaClinica.builder().tenant(p.getTenant()).pacienteId(pacienteId).build());
        h.setHeredofamiliares(texto(d.heredofamiliares()));
        h.setPersonalesPatologicos(texto(d.personalesPatologicos()));
        h.setPersonalesNoPatologicos(texto(d.personalesNoPatologicos()));
        h.setGinecoObstetricos(texto(d.ginecoObstetricos()));
        h.setPadecimientoActual(texto(d.padecimientoActual()));
        h.setInterrogatorioSistemas(texto(d.interrogatorioSistemas()));
        h.setExploracionFisica(texto(d.exploracionFisica()));
        h.setEstudiosPrevios(texto(d.estudiosPrevios()));
        h.setDiagnosticos(texto(d.diagnosticos()));
        h.setPlanTratamiento(texto(d.planTratamiento()));
        h.setPronostico(texto(d.pronostico()));
        h.setActualizadaEn(Instant.now());
        h.setActualizadaPor(principal.usuarioId());
        return datos(historiaRepository.save(h));
    }

    // ------------------------------------------------ consentimientos

    public record ConsentimientoRequest(
            @NotBlank @Size(max = 200) String titulo,
            @NotBlank @Size(max = 20000) String contenido,
            @NotBlank @Size(max = 255) String firmanteNombre,
            @Size(max = 80) String firmanteParentesco,
            @NotBlank String firmaFirmante,
            @Size(max = 255) String testigo1Nombre,
            String testigo1Firma,
            @Size(max = 255) String testigo2Nombre,
            String testigo2Firma) {
    }

    public record ConsentimientoResponse(UUID id, UUID pacienteId, String pacienteNombre, UUID medicoId, String medicoNombre,
                                         String titulo, String contenido, String firmanteNombre, String firmanteParentesco,
                                         String firmaFirmante, String testigo1Nombre, String testigo1Firma,
                                         String testigo2Nombre, String testigo2Firma, Instant creadoEn) {
        static ConsentimientoResponse from(Consentimiento c) {
            return new ConsentimientoResponse(c.getId(), c.getPaciente().getId(), c.getPaciente().getNombre(), c.getMedico().getId(),
                    c.getMedico().getNombre(), c.getTitulo(), c.getContenido(), c.getFirmanteNombre(), c.getFirmanteParentesco(),
                    c.getFirmaFirmante(), c.getTestigo1Nombre(), c.getTestigo1Firma(), c.getTestigo2Nombre(), c.getTestigo2Firma(),
                    c.getCreadoEn());
        }
    }

    @GetMapping("/consentimientos")
    @Transactional(readOnly = true)
    public List<ConsentimientoResponse> consentimientos(@PathVariable UUID pacienteId, @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return consentimientoRepository.findByPacienteIdOrderByCreadoEnDesc(pacienteId).stream().map(ConsentimientoResponse::from).toList();
    }

    @GetMapping("/consentimientos/{id}")
    @Transactional(readOnly = true)
    public ConsentimientoResponse consentimiento(@PathVariable UUID pacienteId, @PathVariable UUID id,
                                                 @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        return consentimientoRepository.findById(id).filter(c -> c.getPaciente().getId().equals(pacienteId))
                .map(ConsentimientoResponse::from)
                .orElseThrow(() -> new NotFoundException("Consentimiento no encontrado"));
    }

    /** Firmado no se modifica ni se borra: no hay endpoint para eso. */
    @PostMapping("/consentimientos")
    @Transactional
    public ResponseEntity<ConsentimientoResponse> firmarConsentimiento(@PathVariable UUID pacienteId,
                                                                       @Valid @RequestBody ConsentimientoRequest r,
                                                                       @AuthenticationPrincipal JwtPrincipal principal) {
        ConsultaService.exigirAccesoClinico(principal.rol());
        Paciente p = paciente(pacienteId);
        boolean mexico = p.getTenant().getPais() == com.goram.clinic.tenant.Pais.MX;
        boolean testigos = texto(r.testigo1Nombre()) != null && texto(r.testigo1Firma()) != null
                && texto(r.testigo2Nombre()) != null && texto(r.testigo2Firma()) != null;
        if (mexico && !testigos) {
            throw new BadRequestException("La NOM-004 pide el nombre y la firma de dos testigos.");
        }
        Consentimiento c = consentimientoRepository.save(Consentimiento.builder()
                .tenant(p.getTenant())
                .paciente(p)
                .medico(usuarioRepository.getReferenceById(principal.usuarioId()))
                .titulo(r.titulo().trim())
                .contenido(r.contenido().trim())
                .firmanteNombre(r.firmanteNombre().trim())
                .firmanteParentesco(texto(r.firmanteParentesco()))
                .firmaFirmante(com.goram.clinic.common.ImagenDataUrl.validar(r.firmaFirmante(), "la firma"))
                .testigo1Nombre(texto(r.testigo1Nombre()))
                .testigo1Firma(texto(r.testigo1Firma()) == null ? null : com.goram.clinic.common.ImagenDataUrl.validar(r.testigo1Firma(), "la firma del testigo"))
                .testigo2Nombre(texto(r.testigo2Nombre()))
                .testigo2Firma(texto(r.testigo2Firma()) == null ? null : com.goram.clinic.common.ImagenDataUrl.validar(r.testigo2Firma(), "la firma del testigo"))
                .build());
        return ResponseEntity.status(HttpStatus.CREATED).body(ConsentimientoResponse.from(
                consentimientoRepository.findById(c.getId()).orElseThrow()));
    }
}
