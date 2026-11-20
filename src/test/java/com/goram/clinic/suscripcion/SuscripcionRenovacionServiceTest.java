package com.goram.clinic.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        lenient().when(billetera.saldo(any())).thenReturn(BigDecimal.ZERO);
        service = new SuscripcionRenovacionService(suscripcionRepository,
                new CobroSuscripcion(pagoRepository, procesadorPago, billetera),
                new AccesoSuscripcion(suscripcionRepository, pagoRepository));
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
