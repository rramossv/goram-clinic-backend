package com.goram.clinic.cita;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// Quien puede ser "el doctor" de una cita: todo DOCTOR, y un ADMIN_CLINICA
// solo si tambien atiende pacientes (el doctor de un consultorio individual).
@ExtendWith(MockitoExtension.class)
class CitaServiceTest {

    @Mock
    private CitaRepository citaRepository;
    @Mock
    private PacienteRepository pacienteRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private TenantRepository tenantRepository;

    private CitaService service;

    private final UUID tenantId = UUID.randomUUID();
    private final Tenant tenant = Tenant.builder().id(tenantId).build();
    private final Paciente paciente = Paciente.builder().id(UUID.randomUUID()).tenant(tenant).nombre("Ana").build();

    @BeforeEach
    void setUp() {
        service = new CitaService(citaRepository, pacienteRepository, usuarioRepository, tenantRepository, org.mockito.Mockito.mock(com.goram.clinic.agenda.DisponibilidadService.class), org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class));
        TenantContext.set(tenantId, false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private CitaRequest requestPara(Usuario doctor) {
        when(pacienteRepository.findById(paciente.getId())).thenReturn(Optional.of(paciente));
        when(usuarioRepository.findById(doctor.getId())).thenReturn(Optional.of(doctor));
        return new CitaRequest(paciente.getId(), doctor.getId(),
                Instant.now().plus(1, ChronoUnit.DAYS), 30, "Control", null);
    }

    private Usuario usuario(Rol rol, boolean atiende) {
        return Usuario.builder().id(UUID.randomUUID()).tenant(tenant).nombre("Dr. X")
                .email("x@x.com").passwordHash("h").rol(rol).atiendePacientes(atiende).build();
    }

    @Test
    void adminQueAtiendePacientesPuedeTenerCitas() {
        Usuario adminDoctor = usuario(Rol.ADMIN_CLINICA, true);
        CitaRequest request = requestPara(adminDoctor);
        when(citaRepository.findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(
                any(), any(), any(), any())).thenReturn(List.of());
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(tenant);
        when(citaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CitaResponse cita = service.crear(request);

        assertThat(cita).isNotNull();
    }

    @Test
    void adminQueNoAtiendeNoPuedeTenerCitas() {
        CitaRequest request = requestPara(usuario(Rol.ADMIN_CLINICA, false));

        assertThatThrownBy(() -> service.crear(request)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void recepcionistaNoPuedeTenerCitas() {
        CitaRequest request = requestPara(usuario(Rol.RECEPCIONISTA, false));

        assertThatThrownBy(() -> service.crear(request)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void pacienteSinCitaEntraDirectoASalaDeEspera() {
        Usuario doctor = usuario(Rol.DOCTOR, false);
        when(pacienteRepository.findById(paciente.getId())).thenReturn(Optional.of(paciente));
        when(usuarioRepository.findById(doctor.getId())).thenReturn(Optional.of(doctor));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(tenant);
        when(citaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CitaResponse cita = service.crearSinCita(new SinCitaRequest(paciente.getId(), doctor.getId(), "  "), null);

        assertThat(cita.estado()).isEqualTo("EN_ESPERA");
        assertThat(cita.origen()).isEqualTo(Cita.ORIGEN_SIN_CITA);
        assertThat(cita.llegadaEn()).isNotNull();
        assertThat(cita.motivo()).isNull();
    }

    @Test
    void pacienteSinCitaNoBloqueaElHorarioDeLaAgenda() {
        Usuario doctor = usuario(Rol.DOCTOR, false);
        CitaRequest request = requestPara(doctor);
        Cita sinCita = Cita.builder().id(UUID.randomUUID()).tenant(tenant).paciente(paciente).doctor(doctor)
                .fechaHora(request.fechaHora()).duracionMinutos(30).origen(Cita.ORIGEN_SIN_CITA).build();
        when(citaRepository.findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(
                any(), any(), any(), any())).thenReturn(List.of(sinCita));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(tenant);
        when(citaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.crear(request)).isNotNull();
    }
}
