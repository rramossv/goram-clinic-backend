package com.goram.clinic.consulta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Consulta clinica completa (V19): signos vitales, CIE-10, receta por lineas y
// el codigo de verificacion que va en el QR de la receta.
class ConsultaClinicaTest {

    private final UUID tenantId = UUID.randomUUID();
    private final Tenant tenant = Tenant.builder().id(tenantId).nombre("Consultorio Demo").build();
    private final ConsultaRepository consultas = mock(ConsultaRepository.class);
    private final CitaRepository citas = mock(CitaRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final ConsultaService service = new ConsultaService(consultas, citas, tenants, mock(NotaAclaratoriaRepository.class), mock(com.goram.clinic.usuario.UsuarioRepository.class));

    @BeforeEach
    void setUp() {
        TenantContext.set(tenantId, false);
        when(tenants.getReferenceById(tenantId)).thenReturn(tenant);
        when(consultas.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Cita cita() {
        Usuario doctor = Usuario.builder().id(UUID.randomUUID()).tenant(tenant).nombre("Dra. Andrea López")
                .email("d@x.com").passwordHash("h").rol(Rol.ADMIN_CLINICA).atiendePacientes(true)
                .especialidad("Medicina interna").jvpm("12345").build();
        Paciente paciente = Paciente.builder().id(UUID.randomUUID()).tenant(tenant).nombre("María José Pérez").build();
        Cita cita = Cita.builder().id(UUID.randomUUID()).tenant(tenant).paciente(paciente).doctor(doctor)
                .fechaHora(Instant.now()).duracionMinutos(30).estado(EstadoCita.PROGRAMADA).build();
        when(citas.findById(cita.getId())).thenReturn(Optional.of(cita));
        return cita;
    }

    private ConsultaRequest request(UUID citaId, List<DiagnosticoItem> dx, List<RecetaItem> rx) {
        return new ConsultaRequest(citaId, "  Dolor de garganta  ", "   ", "Faringe hiperémica",
                (short) 128, (short) 82, (short) 88, (short) 18, new BigDecimal("38.2"), (short) 97,
                new BigDecimal("64.5"), new BigDecimal("158"), null,
                dx, null, rx, null, "Abundantes líquidos", LocalDate.of(2026, 11, 2), null);
    }

    @Test
    void guardaSignosVitalesDiagnosticosYRecetaLimpiandoEspacios() {
        Cita cita = cita();
        ConsultaResponse r = service.crear(request(cita.getId(),
                List.of(new DiagnosticoItem(" J02.9 ", " Faringitis aguda, no especificada ")),
                List.of(new RecetaItem(" Amoxicilina 500 mg ", "1 cápsula", "cada 8 horas", "por 7 días", " "))));

        assertThat(r.motivoConsulta()).isEqualTo("Dolor de garganta");
        assertThat(r.notas()).isNull();
        assertThat(r.presionSistolica()).isEqualTo((short) 128);
        assertThat(r.temperatura()).isEqualByComparingTo("38.2");
        assertThat(r.diagnosticos()).containsExactly(new DiagnosticoItem("J02.9", "Faringitis aguda, no especificada"));
        assertThat(r.recetaItems()).containsExactly(new RecetaItem("Amoxicilina 500 mg", "1 cápsula", "cada 8 horas", "por 7 días", null));
        assertThat(r.proximoControl()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertThat(cita.getEstado()).isEqualTo(EstadoCita.COMPLETADA);
    }

    @Test
    void cadaConsultaRecibeUnCodigoDeVerificacionLegible() {
        ConsultaResponse r = service.crear(request(cita().getId(), List.of(), List.of()));

        assertThat(r.codigoVerificacion()).hasSize(10).matches("[A-HJ-KM-NP-Z2-9]+");
        assertThat(ConsultaService.nuevoCodigoVerificacion()).isNotEqualTo(ConsultaService.nuevoCodigoVerificacion());
    }

    @Test
    void editarNoCambiaElCodigoYMarcaLaFechaDeActualizacion() {
        Cita cita = cita();
        Consulta existente = Consulta.builder().id(UUID.randomUUID()).tenant(tenant).cita(cita).codigoVerificacion("ABCDEFGH23").build();
        when(consultas.findById(existente.getId())).thenReturn(Optional.of(existente));

        ConsultaResponse r = service.actualizar(existente.getId(), request(cita.getId(), List.of(), List.of()));

        assertThat(r.codigoVerificacion()).isEqualTo("ABCDEFGH23");
        assertThat(r.actualizadoEn()).isNotNull();
    }

    @Test
    void laVerificacionPublicaSoloMuestraInicialesDelPaciente() {
        Cita cita = cita();
        Consulta consulta = Consulta.builder().id(UUID.randomUUID()).tenant(tenant).cita(cita).codigoVerificacion("ABCDEFGH23")
                .recetaItems(List.of(new RecetaItem("Loratadina 10 mg", "1 tableta", "cada 24 horas", "por 5 días", null)))
                .build();
        when(consultas.findByCodigoVerificacion("ABCDEFGH23")).thenReturn(Optional.of(consulta));

        VerificacionRecetaResponse v = service.verificar(" abcdefgh23 ");

        assertThat(v.pacienteIniciales()).isEqualTo("M. J. P.");
        assertThat(v.doctorJvpm()).isEqualTo("12345");
        assertThat(v.clinicaNombre()).isEqualTo("Consultorio Demo");
        assertThat(v.medicamentos()).hasSize(1);
    }
}
