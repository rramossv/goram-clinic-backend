package com.goram.clinic.agenda;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.security.JwtPrincipal;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AgendaController {

    private final HorarioAtencionRepository horarioRepository;
    private final BloqueoAgendaRepository bloqueoRepository;
    private final UsuarioRepository usuarioRepository;
    private final TenantRepository tenantRepository;

    public record FranjaHorario(@Min(1) @Max(7) short diaSemana, @NotNull LocalTime horaInicio, @NotNull LocalTime horaFin) {
    }

    public record HorarioResponse(UUID doctorId, short diaSemana, LocalTime horaInicio, LocalTime horaFin) {
        static HorarioResponse from(HorarioAtencion h) {
            return new HorarioResponse(h.getDoctor().getId(), h.getDiaSemana(), h.getHoraInicio(), h.getHoraFin());
        }
    }

    public record BloqueoRequest(@NotNull UUID doctorId, @NotNull Instant desde, @NotNull Instant hasta, @Size(max = 200) String motivo) {
    }

    public record BloqueoResponse(UUID id, UUID doctorId, String doctorNombre, Instant desde, Instant hasta, String motivo) {
        static BloqueoResponse from(BloqueoAgenda b) {
            return new BloqueoResponse(b.getId(), b.getDoctor().getId(), b.getDoctor().getNombre(), b.getDesde(), b.getHasta(), b.getMotivo());
        }
    }

    // El horario de un medico lo cambia el mismo o un administrador.
    private Usuario medicoEditable(UUID doctorId, JwtPrincipal principal) {
        Usuario doctor = usuarioRepository.findById(doctorId)
                .orElseThrow(() -> new NotFoundException("Doctor no encontrado: " + doctorId));
        if (!Rol.ADMIN_CLINICA.name().equals(principal.rol()) && !doctorId.equals(principal.usuarioId())) {
            throw new ForbiddenException("Solo el propio médico o un administrador puede cambiar esta agenda");
        }
        if (doctor.getRol() != Rol.DOCTOR && !doctor.isAtiendePacientes()) {
            throw new BadRequestException("Ese usuario no atiende pacientes");
        }
        return doctor;
    }

    @GetMapping("/horarios")
    @Transactional(readOnly = true)
    public List<HorarioResponse> horarios() {
        return horarioRepository.findAllByOrderByDiaSemanaAscHoraInicioAsc().stream().map(HorarioResponse::from).toList();
    }

    @PutMapping("/horarios/{doctorId}")
    @Transactional
    public List<HorarioResponse> reemplazarHorario(@PathVariable UUID doctorId,
                                                   @Valid @RequestBody @Size(max = 21) List<@Valid FranjaHorario> franjas,
                                                   @AuthenticationPrincipal JwtPrincipal principal) {
        Usuario doctor = medicoEditable(doctorId, principal);
        List<FranjaHorario> ordenadas = franjas.stream()
                .sorted(Comparator.comparingInt(FranjaHorario::diaSemana).thenComparing(FranjaHorario::horaInicio))
                .toList();
        for (int i = 0; i < ordenadas.size(); i++) {
            FranjaHorario f = ordenadas.get(i);
            if (!f.horaInicio().isBefore(f.horaFin())) {
                throw new BadRequestException("Cada franja debe terminar después de empezar");
            }
            if (i > 0 && ordenadas.get(i - 1).diaSemana() == f.diaSemana() && f.horaInicio().isBefore(ordenadas.get(i - 1).horaFin())) {
                throw new BadRequestException("Hay franjas que se traslapan el mismo día");
            }
        }
        horarioRepository.borrarDelDoctor(doctorId);
        horarioRepository.flush();
        var tenant = tenantRepository.getReferenceById(TenantContext.getTenantId());
        return horarioRepository.saveAll(ordenadas.stream()
                        .map(f -> HorarioAtencion.builder().tenant(tenant).doctor(doctor).diaSemana(f.diaSemana())
                                .horaInicio(f.horaInicio()).horaFin(f.horaFin()).build())
                        .toList())
                .stream().map(HorarioResponse::from).toList();
    }

    @GetMapping("/bloqueos")
    @Transactional(readOnly = true)
    public List<BloqueoResponse> bloqueos() {
        // desde hace una semana: la agenda tambien muestra los recientes
        return bloqueoRepository.vigentesDesde(Instant.now().minus(7, ChronoUnit.DAYS)).stream().map(BloqueoResponse::from).toList();
    }

    @PostMapping("/bloqueos")
    @Transactional
    public ResponseEntity<BloqueoResponse> crearBloqueo(@Valid @RequestBody BloqueoRequest request,
                                                        @AuthenticationPrincipal JwtPrincipal principal) {
        Usuario doctor = medicoEditable(request.doctorId(), principal);
        if (!request.desde().isBefore(request.hasta())) {
            throw new BadRequestException("El bloqueo debe terminar después de empezar");
        }
        BloqueoAgenda bloqueo = BloqueoAgenda.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .doctor(doctor)
                .desde(request.desde())
                .hasta(request.hasta())
                .motivo(request.motivo() == null || request.motivo().isBlank() ? null : request.motivo().trim())
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(BloqueoResponse.from(bloqueoRepository.save(bloqueo)));
    }

    @DeleteMapping("/bloqueos/{id}")
    @Transactional
    public ResponseEntity<Void> eliminarBloqueo(@PathVariable UUID id, @AuthenticationPrincipal JwtPrincipal principal) {
        BloqueoAgenda bloqueo = bloqueoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Bloqueo no encontrado: " + id));
        medicoEditable(bloqueo.getDoctor().getId(), principal);
        bloqueoRepository.delete(bloqueo);
        return ResponseEntity.noContent().build();
    }
}
