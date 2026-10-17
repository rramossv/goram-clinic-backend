package com.goram.clinic.plan;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.usuario.UsuarioRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// Sin estos limites, una clinica de 10 doctores podria contratar el plan
// Consultorio ($35, con DTE) en lugar de Profesional/Clinica.
@ExtendWith(MockitoExtension.class)
class LimitesPlanServiceTest {

    @Mock
    private SuscripcionRepository suscripcionRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private PacienteRepository pacienteRepository;

    private LimitesPlanService service;

    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new LimitesPlanService(suscripcionRepository, usuarioRepository, pacienteRepository);
        TenantContext.set(tenantId, false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private void conPlan(Integer limiteUsuarios, Integer limitePacientes) {
        Plan plan = Plan.builder().nombre("Consultorio")
                .limiteUsuarios(limiteUsuarios).limitePacientes(limitePacientes).build();
        when(suscripcionRepository.findByTenantId(tenantId))
                .thenReturn(Optional.of(Suscripcion.builder().plan(plan).build()));
    }

    @Test
    void bloqueaUsuarioNuevoAlLlegarAlLimite() {
        conPlan(2, 1000);
        when(usuarioRepository.countByActivoTrue()).thenReturn(2L);

        assertThatThrownBy(() -> service.verificarCupoUsuario())
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("2 usuarios");
    }

    @Test
    void permiteUsuarioNuevoBajoElLimite() {
        conPlan(2, 1000);
        when(usuarioRepository.countByActivoTrue()).thenReturn(1L);

        assertThatCode(() -> service.verificarCupoUsuario()).doesNotThrowAnyException();
    }

    @Test
    void bloqueaPacienteNuevoAlLlegarAlLimite() {
        conPlan(2, 1000);
        when(pacienteRepository.countByActivoTrue()).thenReturn(1000L);

        assertThatThrownBy(() -> service.verificarCupoPaciente())
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void consultorioNoPuedeAgregarUnSegundoMedico() {
        Plan plan = Plan.builder().nombre("Consultorio").limiteUsuarios(2).limiteDoctores(1).build();
        when(suscripcionRepository.findByTenantId(tenantId))
                .thenReturn(Optional.of(Suscripcion.builder().plan(plan).build()));
        when(usuarioRepository.countByActivoTrueAndAtiendePacientesTrue()).thenReturn(1L);

        assertThatThrownBy(() -> service.verificarCupoDoctor())
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("1 médico");
    }

    @Test
    void limiteNuloSignificaSinLimite() {
        conPlan(null, null);

        assertThatCode(() -> service.verificarCupoUsuario()).doesNotThrowAnyException();
        assertThatCode(() -> service.verificarCupoPaciente()).doesNotThrowAnyException();
        assertThatCode(() -> service.verificarCupoDoctor()).doesNotThrowAnyException();
    }
}
