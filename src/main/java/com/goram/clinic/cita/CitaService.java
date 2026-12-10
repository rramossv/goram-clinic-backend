package com.goram.clinic.cita;

import com.goram.clinic.agenda.DisponibilidadService;
import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CitaService {

    private static final int DURACION_DEFECTO_MINUTOS = 30;
    private static final int VENTANA_CONFLICTO_HORAS = 6;

    private final CitaRepository citaRepository;
    private final PacienteRepository pacienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final TenantRepository tenantRepository;
    private final DisponibilidadService disponibilidadService;
    private final org.springframework.context.ApplicationEventPublisher eventos;

    @Transactional
    public CitaResponse crear(CitaRequest request) {
        Paciente paciente = pacienteRepository.findById(request.pacienteId())
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + request.pacienteId()));

        Usuario doctor = usuarioRepository.findById(request.doctorId())
                .orElseThrow(() -> new NotFoundException("Doctor no encontrado: " + request.doctorId()));

        // DOCTOR, o un ADMIN_CLINICA que tambien es medico (consultorio individual)
        if (doctor.getRol() != Rol.DOCTOR && !doctor.isAtiendePacientes()) {
            throw new BadRequestException("El usuario " + doctor.getEmail() + " no atiende pacientes");
        }

        int duracion = request.duracionMinutos() != null ? request.duracionMinutos() : DURACION_DEFECTO_MINUTOS;
        Instant inicio = request.fechaHora();
        Instant fin = inicio.plus(duracion, ChronoUnit.MINUTES);

        if (hayTraslape(doctor.getId(), inicio, fin, null)) {
            throw new ConflictException("El doctor ya tiene una cita programada en ese horario");
        }
        disponibilidadService.validar(doctor.getId(), inicio, fin, Boolean.TRUE.equals(request.fueraDeHorario()), doctor.getTenant().zona());

        Cita cita = Cita.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .paciente(paciente)
                .doctor(doctor)
                .fechaHora(inicio)
                .duracionMinutos(duracion)
                .motivo(request.motivo())
                .build();

        return CitaResponse.from(citaRepository.save(cita));
    }

    // Paciente sin cita: no ocupa horario en la agenda (no choca con citas ni
    // con el horario de atencion); entra directo a sala de espera y su hora de
    // llegada lo ordena en la fila junto a los que si tenian cita.
    @Transactional
    public CitaResponse crearSinCita(SinCitaRequest request, UUID marcadoPor) {
        Paciente paciente = pacienteRepository.findById(request.pacienteId())
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + request.pacienteId()));
        Usuario doctor = usuarioRepository.findById(request.doctorId())
                .orElseThrow(() -> new NotFoundException("Doctor no encontrado: " + request.doctorId()));
        if (doctor.getRol() != Rol.DOCTOR && !doctor.isAtiendePacientes()) {
            throw new BadRequestException("El usuario " + doctor.getEmail() + " no atiende pacientes");
        }
        Instant ahora = Instant.now();
        String motivo = request.motivo() != null && !request.motivo().isBlank() ? request.motivo().trim() : null;
        Cita cita = Cita.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .paciente(paciente)
                .doctor(doctor)
                .fechaHora(ahora)
                .duracionMinutos(DURACION_DEFECTO_MINUTOS)
                .motivo(motivo)
                .estado(EstadoCita.EN_ESPERA)
                .llegadaEn(ahora)
                .origen(Cita.ORIGEN_SIN_CITA)
                .build();
        cita = citaRepository.save(cita);
        eventos.publishEvent(new CitaLlegoEvent(cita.getId(), TenantContext.getTenantId(), marcadoPor));
        return CitaResponse.from(cita);
    }

    // Reprogramar: cambia doctor, horario, duracion o motivo. Solo citas aun
    // por atender; el traslape se verifica excluyendo a la propia cita.
    @Transactional
    public CitaResponse actualizar(UUID id, CitaRequest request) {
        Cita cita = citaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Cita no encontrada: " + id));
        if (cita.getEstado() != EstadoCita.PROGRAMADA && cita.getEstado() != EstadoCita.CONFIRMADA) {
            throw new BadRequestException("Solo se pueden reprogramar citas programadas o confirmadas");
        }
        Paciente paciente = pacienteRepository.findById(request.pacienteId())
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + request.pacienteId()));
        Usuario doctor = usuarioRepository.findById(request.doctorId())
                .orElseThrow(() -> new NotFoundException("Doctor no encontrado: " + request.doctorId()));
        if (doctor.getRol() != Rol.DOCTOR && !doctor.isAtiendePacientes()) {
            throw new BadRequestException("El usuario " + doctor.getEmail() + " no atiende pacientes");
        }

        int duracion = request.duracionMinutos() != null ? request.duracionMinutos() : cita.getDuracionMinutos();
        Instant inicio = request.fechaHora();
        Instant fin = inicio.plus(duracion, ChronoUnit.MINUTES);
        if (hayTraslape(doctor.getId(), inicio, fin, cita.getId())) {
            throw new ConflictException("El doctor ya tiene una cita programada en ese horario");
        }
        disponibilidadService.validar(doctor.getId(), inicio, fin, Boolean.TRUE.equals(request.fueraDeHorario()), doctor.getTenant().zona());

        cita.setPaciente(paciente);
        cita.setDoctor(doctor);
        cita.setFechaHora(inicio);
        cita.setDuracionMinutos(duracion);
        cita.setMotivo(request.motivo());
        // un horario nuevo merece un recordatorio nuevo
        cita.setRecordatorioEnviadoEn(null);
        return CitaResponse.from(citaRepository.save(cita));
    }

    @Transactional(readOnly = true)
    public List<CitaResponse> listar(UUID doctorId) {
        List<Cita> citas = doctorId != null
                ? citaRepository.findByDoctorIdOrderByFechaHoraAsc(doctorId)
                : citaRepository.findAllByOrderByFechaHoraAsc();
        return citas.stream().map(CitaResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public CitaResponse obtener(UUID id) {
        return citaRepository.findById(id)
                .map(CitaResponse::from)
                .orElseThrow(() -> new NotFoundException("Cita no encontrada: " + id));
    }

    @Transactional
    public CitaResponse cambiarEstado(UUID id, EstadoCita nuevoEstado) {
        return cambiarEstado(id, nuevoEstado, null);
    }

    @Transactional
    public CitaResponse cambiarEstado(UUID id, EstadoCita nuevoEstado, UUID marcadoPor) {
        Cita cita = citaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Cita no encontrada: " + id));
        // la primera vez que llega o entra a consulta queda la hora: mide la espera
        if (nuevoEstado == EstadoCita.EN_ESPERA && cita.getLlegadaEn() == null) {
            cita.setLlegadaEn(Instant.now());
            eventos.publishEvent(new CitaLlegoEvent(cita.getId(), TenantContext.getTenantId(), marcadoPor));
        }
        if (nuevoEstado == EstadoCita.EN_CONSULTA) {
            if (cita.getLlegadaEn() == null) {
                cita.setLlegadaEn(Instant.now());
            }
            if (cita.getAtencionInicioEn() == null) {
                cita.setAtencionInicioEn(Instant.now());
            }
        }
        cita.setEstado(nuevoEstado);
        return CitaResponse.from(citaRepository.save(cita));
    }

    private boolean hayTraslape(UUID doctorId, Instant inicio, Instant fin, UUID excluirCitaId) {
        Instant desde = inicio.minus(VENTANA_CONFLICTO_HORAS, ChronoUnit.HOURS);
        List<Cita> candidatas = citaRepository
                .findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(
                        doctorId, EstadoCita.CANCELADA, desde, fin);

        return candidatas.stream()
                .filter(c -> excluirCitaId == null || !c.getId().equals(excluirCitaId))
                .filter(c -> !Cita.ORIGEN_SIN_CITA.equals(c.getOrigen()))
                .anyMatch(c -> {
                    Instant otroInicio = c.getFechaHora();
                    Instant otroFin = otroInicio.plus(c.getDuracionMinutos(), ChronoUnit.MINUTES);
                    return inicio.isBefore(otroFin) && otroInicio.isBefore(fin);
                });
    }
}
