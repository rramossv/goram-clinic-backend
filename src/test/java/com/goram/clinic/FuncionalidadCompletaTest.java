package com.goram.clinic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.goram.clinic.agenda.DisponibilidadService;
import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.CitaRequest;
import com.goram.clinic.cita.CitaService;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.consulta.ConsultaRepository;
import com.goram.clinic.consulta.ConsultaRequest;
import com.goram.clinic.consulta.ConsultaService;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.ProcesadorPago;
import com.goram.clinic.plan.LimitesPlanService;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.plan.PlanRepository;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.suscripcion.SuscripcionService;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.ActualizarUsuarioRequest;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import com.goram.clinic.usuario.UsuarioService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

// Cubre los huecos funcionales cerrados en la auditoria: reprogramar citas,
// consulta que atiende la cita, privacidad clinica de la recepcion, cambio de
// plan respetando limites y edicion de personal.
class FuncionalidadCompletaTest {

    private final UUID tenantId = UUID.randomUUID();
    private final Tenant tenant = Tenant.builder().id(tenantId).build();

    @BeforeEach
    void setUp() {
        TenantContext.set(tenantId, false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Usuario doctor() {
        return Usuario.builder().id(UUID.randomUUID()).tenant(tenant).nombre("Dra").email("d@x.com")
                .passwordHash("h").rol(Rol.DOCTOR).atiendePacientes(true).build();
    }

    private Cita cita(EstadoCita estado, Usuario doctor, Paciente paciente) {
        return Cita.builder().id(UUID.randomUUID()).tenant(tenant).paciente(paciente).doctor(doctor)
                .fechaHora(Instant.now().plus(1, ChronoUnit.DAYS)).duracionMinutos(30).estado(estado).build();
    }

    // ---------- reprogramar ----------

    @Test
    void reprogramarCambiaHorarioYReiniciaRecordatorio() {
        CitaRepository citas = mock(CitaRepository.class);
        PacienteRepository pacientes = mock(PacienteRepository.class);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        CitaService service = new CitaService(citas, pacientes, usuarios, mock(TenantRepository.class), mock(DisponibilidadService.class), mock(org.springframework.context.ApplicationEventPublisher.class));

        Usuario dra = doctor();
        Paciente paciente = Paciente.builder().id(UUID.randomUUID()).tenant(tenant).nombre("Ana").build();
        Cita cita = cita(EstadoCita.CONFIRMADA, dra, paciente);
        cita.setRecordatorioEnviadoEn(Instant.now());
        when(citas.findById(cita.getId())).thenReturn(Optional.of(cita));
        when(pacientes.findById(paciente.getId())).thenReturn(Optional.of(paciente));
        when(usuarios.findById(dra.getId())).thenReturn(Optional.of(dra));
        when(citas.findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(any(), any(), any(), any()))
                .thenReturn(List.of(cita)); // la propia cita no cuenta como traslape
        when(citas.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Instant nuevaHora = Instant.now().plus(3, ChronoUnit.DAYS);
        service.actualizar(cita.getId(), new CitaRequest(paciente.getId(), dra.getId(), nuevaHora, 45, "Control", null));

        assertThat(cita.getFechaHora()).isEqualTo(nuevaHora);
        assertThat(cita.getDuracionMinutos()).isEqualTo(45);
        assertThat(cita.getRecordatorioEnviadoEn()).isNull();
    }

    @Test
    void noSeReprogramaUnaCitaYaAtendida() {
        CitaRepository citas = mock(CitaRepository.class);
        CitaService service = new CitaService(citas, mock(PacienteRepository.class), mock(UsuarioRepository.class),
                mock(TenantRepository.class), mock(DisponibilidadService.class), mock(org.springframework.context.ApplicationEventPublisher.class));
        Cita cita = cita(EstadoCita.COMPLETADA, doctor(), Paciente.builder().id(UUID.randomUUID()).build());
        when(citas.findById(cita.getId())).thenReturn(Optional.of(cita));

        assertThatThrownBy(() -> service.actualizar(cita.getId(),
                new CitaRequest(UUID.randomUUID(), UUID.randomUUID(), Instant.now().plus(2, ChronoUnit.DAYS), 30, null, null)))
                .isInstanceOf(BadRequestException.class);
    }

    // ---------- consultas ----------

    @Test
    void registrarConsultaMarcaLaCitaComoAtendida() {
        ConsultaRepository consultas = mock(ConsultaRepository.class);
        CitaRepository citas = mock(CitaRepository.class);
        TenantRepository tenants = mock(TenantRepository.class);
        ConsultaService service = new ConsultaService(consultas, citas, tenants, mock(com.goram.clinic.consulta.NotaAclaratoriaRepository.class), mock(com.goram.clinic.usuario.UsuarioRepository.class));

        Cita cita = cita(EstadoCita.CONFIRMADA, doctor(), Paciente.builder().id(UUID.randomUUID()).nombre("Ana").build());
        when(citas.findById(cita.getId())).thenReturn(Optional.of(cita));
        when(tenants.getReferenceById(tenantId)).thenReturn(tenant);
        when(consultas.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.crear(new ConsultaRequest(cita.getId(), null, "notas", null, null, null, null, null, null, null,
                null, null, null, List.of(), "faringitis", List.of(), "amoxicilina", null, null, null));

        assertThat(cita.getEstado()).isEqualTo(EstadoCita.COMPLETADA);
    }

    @Test
    void laRecepcionNoAccedeANotasClinicas() {
        assertThatThrownBy(() -> ConsultaService.exigirAccesoClinico("RECEPCIONISTA"))
                .isInstanceOf(ForbiddenException.class);
        ConsultaService.exigirAccesoClinico("DOCTOR");
        ConsultaService.exigirAccesoClinico("ADMIN_CLINICA");
    }

    // ---------- cambio de plan ----------

    private SuscripcionService suscripcionService(SuscripcionRepository subs, PlanRepository planes,
                                                  UsuarioRepository usuarios, PacienteRepository pacientes) {
        PagoRepository pagos = mock(PagoRepository.class);
        return new SuscripcionService(subs, mock(com.goram.clinic.suscripcion.CobroSuscripcion.class), planes, usuarios, pacientes,
                new com.goram.clinic.suscripcion.AccesoSuscripcion(subs, pagos), mock(com.goram.clinic.suscripcion.CobroAutomatico.class));
    }

    @Test
    void noSeBajaAUnPlanDondeNoCabenLosMedicos() {
        SuscripcionRepository subs = mock(SuscripcionRepository.class);
        PlanRepository planes = mock(PlanRepository.class);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        Plan clinica = Plan.builder().id(UUID.randomUUID()).codigo("CLINICA").nombre("Clinica").activo(true).build();
        Plan consultorio = Plan.builder().id(UUID.randomUUID()).codigo("CONSULTORIO").nombre("Consultorio")
                .activo(true).limiteUsuarios(2).limiteDoctores(1).build();
        when(subs.findByTenantId(tenantId)).thenReturn(Optional.of(Suscripcion.builder().plan(clinica).build()));
        when(planes.findByCodigo("CONSULTORIO")).thenReturn(Optional.of(consultorio));
        when(usuarios.countByActivoTrue()).thenReturn(2L);
        when(usuarios.countByActivoTrueAndAtiendePacientesTrue()).thenReturn(2L);

        assertThatThrownBy(() -> suscripcionService(subs, planes, usuarios, mock(PacienteRepository.class))
                .cambiarPlan("CONSULTORIO", "ADMIN_CLINICA"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("médicos");
    }

    @Test
    void subirDePlanFuncionaYSoloLoHaceUnAdmin() {
        SuscripcionRepository subs = mock(SuscripcionRepository.class);
        PlanRepository planes = mock(PlanRepository.class);
        Plan consultorio = Plan.builder().id(UUID.randomUUID()).codigo("CONSULTORIO").nombre("Consultorio").activo(true).build();
        Plan pro = Plan.builder().id(UUID.randomUUID()).codigo("CONSULTORIO_PRO").nombre("Consultorio Pro")
                .activo(true).limiteUsuarios(2).limiteDoctores(1).build();
        Suscripcion suscripcion = Suscripcion.builder().id(UUID.randomUUID()).tenant(tenant).plan(consultorio).build();
        when(subs.findByTenantId(tenantId)).thenReturn(Optional.of(suscripcion));
        when(planes.findByCodigo("CONSULTORIO_PRO")).thenReturn(Optional.of(pro));
        when(subs.save(any())).thenAnswer(inv -> inv.getArgument(0));
        SuscripcionService service = suscripcionService(subs, planes, mock(UsuarioRepository.class), mock(PacienteRepository.class));

        assertThatThrownBy(() -> service.cambiarPlan("CONSULTORIO_PRO", "DOCTOR")).isInstanceOf(ForbiddenException.class);
        service.cambiarPlan("CONSULTORIO_PRO", "ADMIN_CLINICA");
        assertThat(suscripcion.getPlan()).isEqualTo(pro);
    }

    // ---------- editar personal ----------

    @Test
    void unAdminNoPuedeCambiarSuPropioRol() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        UsuarioService service = new UsuarioService(usuarios, mock(TenantRepository.class),
                mock(PasswordEncoder.class), mock(LimitesPlanService.class));
        UUID miId = UUID.randomUUID();
        Usuario yo = Usuario.builder().id(miId).nombre("Admin").email("a@x.com").passwordHash("h")
                .rol(Rol.ADMIN_CLINICA).build();
        when(usuarios.findById(miId)).thenReturn(Optional.of(yo));

        assertThatThrownBy(() -> service.actualizar(miId,
                new ActualizarUsuarioRequest("Admin", Rol.RECEPCIONISTA, null), "ADMIN_CLINICA", miId))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void pasarARecepcionistaQuitaLaAgendaPropia() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        UsuarioService service = new UsuarioService(usuarios, mock(TenantRepository.class),
                mock(PasswordEncoder.class), mock(LimitesPlanService.class));
        Usuario dra = doctor();
        when(usuarios.findById(dra.getId())).thenReturn(Optional.of(dra));
        when(usuarios.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.actualizar(dra.getId(), new ActualizarUsuarioRequest("Dra. Editada", Rol.RECEPCIONISTA, null),
                "ADMIN_CLINICA", UUID.randomUUID());

        assertThat(dra.getNombre()).isEqualTo("Dra. Editada");
        assertThat(dra.isAtiendePacientes()).isFalse();
    }
}
