package com.goram.clinic.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.pago.wompi.WompiCliente;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.ProcesadorPago;
import com.goram.clinic.pago.ResultadoCobro;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.referido.BilleteraService;
import com.goram.clinic.tenant.EstadoTenant;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// Este es el cobro real de la mensualidad de la clinica (el ingreso de
// GoRam). Si esta logica falla, o se le sigue cobrando a alguien que ya no
// pago, o se le corta el acceso a alguien que si pago -- ambos son
// escenarios que le cuestan dinero o confianza a GoRam.
@ExtendWith(MockitoExtension.class)
class SuscripcionRenovacionServiceTest {

    @Mock
    private SuscripcionRepository suscripcionRepository;
    @Mock
    private PagoRepository pagoRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private ProcesadorPago procesadorPago;

    private SuscripcionRenovacionService service;

    private Suscripcion suscripcionActiva(EstadoTenant estadoTenant) {
        Tenant tenant = Tenant.builder().id(UUID.randomUUID()).estado(estadoTenant).build();
        Plan plan = Plan.builder().precioMensual(new BigDecimal("45.00")).nombre("Profesional").build();
        return Suscripcion.builder()
                .id(UUID.randomUUID())
                .tenant(tenant)
                .plan(plan)
                .estado(EstadoSuscripcion.ACTIVA)
                .proximaFechaCobro(Instant.now().minus(1, ChronoUnit.DAYS))
                .build();
    }

    @Mock
    private BilleteraService billetera;
    @Mock
    private WompiCliente wompi;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private EmailSender emailSender;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        lenient().when(billetera.saldo(any())).thenReturn(BigDecimal.ZERO);
        lenient().when(wompi.configurado()).thenReturn(false);
        CobroSuscripcion cobro = new CobroSuscripcion(pagoRepository, procesadorPago, billetera, wompi);
        AccesoSuscripcion acceso = new AccesoSuscripcion(suscripcionRepository, pagoRepository);
        service = new SuscripcionRenovacionService(suscripcionRepository, cobro, acceso, usuarioRepository, emailSender,
                new CobroAutomatico(suscripcionRepository, pagoRepository, wompi, cobro, acceso));
    }

    @Test
    void conCobroAutomaticoAfiliadoSeEsperaAWompiAntesDePedirElPago() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        suscripcion.setRecurrenteId("rec-1");
        suscripcion.setRecurrenteAfiliadoEn(Instant.now().minus(20, ChronoUnit.DAYS));
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));

        service.renovarActivasVencidas();

        // vencio ayer: Wompi cobra ese dia, no se crea cobro ni se marca pendiente
        org.assertj.core.api.Assertions.assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.ACTIVA);
        org.mockito.Mockito.verifyNoInteractions(procesadorPago);
        org.mockito.Mockito.verify(pagoRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void conPrecioEspecialSeCobraElPactadoYNoElDelPlan() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        suscripcion.getTenant().setPrecioEspecial(new BigDecimal("25.00"));
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));
        when(procesadorPago.cobrar(eq(new BigDecimal("25.00")), any())).thenReturn(new ResultadoCobro(true, "ref-25", "ok"));
        when(procesadorPago.nombre()).thenReturn("SIMULADO");
        when(pagoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.renovarActivasVencidas();

        ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pago.capture());
        assertThat(pago.getValue().getMonto()).isEqualByComparingTo("25.00");
        assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.ACTIVA);
    }

    @Test
    void conWompiLaRenovacionCreaUnEnlaceYSeLoMandaAlAdministrador() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        Instant fechaOriginal = suscripcion.getProximaFechaCobro();
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));
        when(billetera.saldo(suscripcion.getTenant().getId())).thenReturn(new BigDecimal("3.00"));
        when(wompi.configurado()).thenReturn(true);
        when(pagoRepository.save(any())).thenAnswer(inv -> {
            Pago p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(UUID.randomUUID());
            }
            return p;
        });
        when(wompi.crearEnlace(any(), eq(new BigDecimal("42.00")), any(), any(), any()))
                .thenReturn(new WompiCliente.Enlace("77", "https://lk.wompi.sv/abc"));
        when(usuarioRepository.findByTenant_IdAndRolAndActivoTrue(suscripcion.getTenant().getId(), Rol.ADMIN_CLINICA))
                .thenReturn(List.of(Usuario.builder().email("doctor@ejemplo.sv").build()));

        service.renovarActivasVencidas();

        verify(procesadorPago, never()).cobrar(any(), any());
        // el saldo solo se descuenta cuando Wompi confirma el pago
        verify(billetera, never()).descontar(any(), any(), any(), any());
        assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.PENDIENTE_PAGO);
        assertThat(suscripcion.getProximaFechaCobro()).isEqualTo(fechaOriginal);
        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(emailSender).enviar(eq("doctor@ejemplo.sv"), any(), cuerpo.capture());
        assertThat(cuerpo.getValue()).contains("https://lk.wompi.sv/abc").contains("$42.00");
    }

    @Test
    void elSaldoDeReferidosSeDescuentaAntesDeCobrarALaTarjeta() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));
        when(billetera.saldo(suscripcion.getTenant().getId())).thenReturn(new BigDecimal("10.00"));
        when(procesadorPago.cobrar(eq(new BigDecimal("35.00")), any())).thenReturn(new ResultadoCobro(true, "ref-9", "ok"));
        when(procesadorPago.nombre()).thenReturn("SIMULADO");
        when(pagoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.renovarActivasVencidas();

        // $45 del plan: $10 de la billetera y $35 a la tarjeta
        ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pago.capture());
        assertThat(pago.getValue().getMonto()).isEqualByComparingTo("35.00");
        assertThat(pago.getValue().getCubiertoBilletera()).isEqualByComparingTo("10.00");
        verify(billetera).descontar(eq(suscripcion.getTenant().getId()), eq(new BigDecimal("10.00")), any(), any());
        assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.ACTIVA);
    }

    @Test
    void siElSaldoCubreTodoNoSeTocaLaTarjeta() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));
        when(billetera.saldo(suscripcion.getTenant().getId())).thenReturn(new BigDecimal("50.00"));
        when(pagoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.renovarActivasVencidas();

        verify(procesadorPago, never()).cobrar(any(), any());
        ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pago.capture());
        assertThat(pago.getValue().getMonto()).isEqualByComparingTo("0");
        assertThat(pago.getValue().getMetodo()).isEqualTo(CobroSuscripcion.METODO_BILLETERA);
        assertThat(pago.getValue().getEstado()).isEqualTo(EstadoPago.EXITOSO);
        // solo se usa lo del mes; los $5 restantes quedan para el siguiente
        verify(billetera).descontar(eq(suscripcion.getTenant().getId()), eq(new BigDecimal("45.00")), any(), any());
    }

    @Test
    void cobroExitosoAvanzaLaProximaFechaYQuedaActiva() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));
        when(procesadorPago.cobrar(eq(new BigDecimal("45.00")), any()))
                .thenReturn(new ResultadoCobro(true, "ref-123", "ok"));
        when(procesadorPago.nombre()).thenReturn("SIMULADO");
        when(pagoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.renovarActivasVencidas();

        assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.ACTIVA);
        assertThat(suscripcion.getProximaFechaCobro()).isAfter(Instant.now().plus(29, ChronoUnit.DAYS));

        ArgumentCaptor<Pago> pagoCaptor = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pagoCaptor.capture());
        assertThat(pagoCaptor.getValue().getEstado()).isEqualTo(EstadoPago.EXITOSO);
        assertThat(pagoCaptor.getValue().getReferenciaPasarela()).isEqualTo("ref-123");

        verify(suscripcionRepository).save(suscripcion);
    }

    @Test
    void cobroFallidoDejaLaSuscripcionComoPendienteDePago() {
        Suscripcion suscripcion = suscripcionActiva(EstadoTenant.ACTIVO);
        Instant fechaOriginal = suscripcion.getProximaFechaCobro();
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.ACTIVA), any()))
                .thenReturn(List.of(suscripcion));
        when(procesadorPago.cobrar(any(), any()))
                .thenReturn(new ResultadoCobro(false, null, "tarjeta rechazada"));
        when(procesadorPago.nombre()).thenReturn("SIMULADO");
        when(pagoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.renovarActivasVencidas();

        assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.PENDIENTE_PAGO);
        // no se le adelanta el ciclo a alguien a quien no se le pudo cobrar
        assertThat(suscripcion.getProximaFechaCobro()).isEqualTo(fechaOriginal);

        ArgumentCaptor<Pago> pagoCaptor = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pagoCaptor.capture());
        assertThat(pagoCaptor.getValue().getEstado()).isEqualTo(EstadoPago.FALLIDO);
    }

    @Test
    void sinPagoNuncaHayAccesoYConRenovacionFallidaHayTresDiasDeGracia() {
        AccesoSuscripcion acceso = new AccesoSuscripcion(suscripcionRepository, pagoRepository);
        Suscripcion nueva = suscripcionActiva(EstadoTenant.ACTIVO);
        nueva.setEstado(EstadoSuscripcion.PENDIENTE_PAGO);
        nueva.setProximaFechaCobro(Instant.now());
        when(pagoRepository.existsBySuscripcionIdAndEstado(nueva.getId(), EstadoPago.EXITOSO)).thenReturn(false);
        // se registro y no pago: bloqueada desde el primer minuto
        assertThat(acceso.requierePago(nueva)).isTrue();

        Suscripcion renovacion = suscripcionActiva(EstadoTenant.ACTIVO);
        renovacion.setEstado(EstadoSuscripcion.PENDIENTE_PAGO);
        when(pagoRepository.existsBySuscripcionIdAndEstado(renovacion.getId(), EstadoPago.EXITOSO)).thenReturn(true);
        renovacion.setProximaFechaCobro(Instant.now().minus(2, ChronoUnit.DAYS));
        assertThat(acceso.requierePago(renovacion)).isFalse();
        renovacion.setProximaFechaCobro(Instant.now().minus(4, ChronoUnit.DAYS));
        assertThat(acceso.requierePago(renovacion)).isTrue();

        assertThat(acceso.requierePago(suscripcionActiva(EstadoTenant.ACTIVO))).isFalse();
    }

    @Test
    void suspendeClinicaTrasVencerElPlazoDeGracia() {
        Tenant tenant = Tenant.builder().id(UUID.randomUUID()).estado(EstadoTenant.ACTIVO).build();
        Suscripcion suscripcion = Suscripcion.builder()
                .id(UUID.randomUUID())
                .tenant(tenant)
                .plan(Plan.builder().precioMensual(new BigDecimal("45.00")).build())
                .estado(EstadoSuscripcion.PENDIENTE_PAGO)
                .proximaFechaCobro(Instant.now().minus(10, ChronoUnit.DAYS))
                .build();
        when(suscripcionRepository.findByEstadoAndProximaFechaCobroLessThanEqual(eq(EstadoSuscripcion.PENDIENTE_PAGO), any()))
                .thenReturn(List.of(suscripcion));

        service.suspenderPendientesVencidas();

        assertThat(suscripcion.getEstado()).isEqualTo(EstadoSuscripcion.SUSPENDIDA);
        // la clinica sigue pudiendo ingresar, pero solo para pagar
        assertThat(tenant.getEstado()).isEqualTo(EstadoTenant.ACTIVO);
        verify(suscripcionRepository).save(suscripcion);
    }
}
