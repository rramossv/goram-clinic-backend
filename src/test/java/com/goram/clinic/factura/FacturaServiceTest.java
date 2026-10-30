package com.goram.clinic.factura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.suscripcion.EstadoSuscripcion;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.ModoIva;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// CLAUDE.md seccion 6: el IVA (13%) se calcula sobre el monto antes de
// impuesto, y la FE debe quedar bloqueada para planes que no la incluyen.
// Estos dos puntos son los que mas dinero/cumplimiento legal comprometen si
// se rompen, por eso llevan test dedicado.
@ExtendWith(MockitoExtension.class)
class FacturaServiceTest {

    @Mock
    private FacturaRepository facturaRepository;
    @Mock
    private PacienteRepository pacienteRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private SuscripcionRepository suscripcionRepository;

    private FacturaService facturaService;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID pacienteId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        facturaService = new FacturaService(facturaRepository, pacienteRepository, tenantRepository, suscripcionRepository);
        TenantContext.set(tenantId, false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Paciente paciente() {
        return Paciente.builder().id(pacienteId).nombre("Maria Lopez").build();
    }

    @Test
    void calculaSubtotalIvaYTotalCorrectamente() {
        when(pacienteRepository.findById(pacienteId)).thenReturn(Optional.of(paciente()));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(Tenant.builder().id(tenantId).modoIva(ModoIva.AGREGADO).build());
        when(facturaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaRequest request = new FacturaRequest(
                pacienteId,
                TipoDte.SIMPLE,
                List.of(new FacturaItemRequest("Consulta general", 1, new BigDecimal("50.00"))));

        FacturaResponse response = facturaService.crear(request);

        // subtotal 50.00 * 13% = 6.50 -> total 56.50
        assertThat(response.subtotal()).isEqualByComparingTo("50.00");
        assertThat(response.iva()).isEqualByComparingTo("6.50");
        assertThat(response.total()).isEqualByComparingTo("56.50");
    }

    @Test
    void sumaVariosItemsAntesDeAplicarElIva() {
        when(pacienteRepository.findById(pacienteId)).thenReturn(Optional.of(paciente()));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(Tenant.builder().id(tenantId).modoIva(ModoIva.AGREGADO).build());
        when(facturaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaRequest request = new FacturaRequest(
                pacienteId,
                TipoDte.SIMPLE,
                List.of(
                        new FacturaItemRequest("Consulta", 1, new BigDecimal("30.00")),
                        new FacturaItemRequest("Medicamento", 2, new BigDecimal("10.00"))));

        FacturaResponse response = facturaService.crear(request);

        // subtotal (30 + 2*10) = 50.00 -> iva 6.50 -> total 56.50
        assertThat(response.subtotal()).isEqualByComparingTo("50.00");
        assertThat(response.iva()).isEqualByComparingTo("6.50");
        assertThat(response.total()).isEqualByComparingTo("56.50");
    }

    @Test
    void rechazaFacturaElectronicaSiElPlanNoLaIncluye() {
        when(pacienteRepository.findById(pacienteId)).thenReturn(Optional.of(paciente()));
        Plan planBasico = Plan.builder().codigo("BASICO").incluyeFacturacionElectronica(false).build();
        Suscripcion suscripcion = Suscripcion.builder()
                .plan(planBasico)
                .estado(EstadoSuscripcion.ACTIVA)
                .proximaFechaCobro(Instant.now())
                .build();
        when(suscripcionRepository.findByTenantId(tenantId)).thenReturn(Optional.of(suscripcion));

        FacturaRequest request = new FacturaRequest(
                pacienteId,
                TipoDte.FE,
                List.of(new FacturaItemRequest("Consulta", 1, new BigDecimal("50.00"))));

        assertThatThrownBy(() -> facturaService.crear(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("BASICO");
    }

    @Test
    void permiteFacturaElectronicaSiElPlanLaIncluye() {
        when(pacienteRepository.findById(pacienteId)).thenReturn(Optional.of(paciente()));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(Tenant.builder().id(tenantId).modoIva(ModoIva.AGREGADO).build());
        when(facturaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Plan planProfesional = Plan.builder().codigo("PROFESIONAL").incluyeFacturacionElectronica(true).build();
        Suscripcion suscripcion = Suscripcion.builder()
                .plan(planProfesional)
                .estado(EstadoSuscripcion.ACTIVA)
                .proximaFechaCobro(Instant.now())
                .build();
        when(suscripcionRepository.findByTenantId(tenantId)).thenReturn(Optional.of(suscripcion));

        FacturaRequest request = new FacturaRequest(
                pacienteId,
                TipoDte.FE,
                List.of(new FacturaItemRequest("Consulta", 1, new BigDecimal("50.00"))));

        FacturaResponse response = facturaService.crear(request);

        assertThat(response.total()).isEqualByComparingTo("56.50");
    }

    @Test
    void conIvaIncluidoElPacientePagaElPrecioYElIvaSeDesglosa() {
        when(pacienteRepository.findById(pacienteId)).thenReturn(Optional.of(paciente()));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(Tenant.builder().id(tenantId).modoIva(ModoIva.INCLUIDO).build());
        when(facturaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaResponse response = facturaService.crear(new FacturaRequest(pacienteId, TipoDte.SIMPLE,
                List.of(new FacturaItemRequest("Consulta", 1, new BigDecimal("40.00")))));

        // 40.00 / 1.13 = 35.40 de base y 4.60 de IVA: el total sigue siendo 40
        assertThat(response.total()).isEqualByComparingTo("40.00");
        assertThat(response.subtotal()).isEqualByComparingTo("35.40");
        assertThat(response.iva()).isEqualByComparingTo("4.60");
        assertThat(response.modoIva()).isEqualTo("INCLUIDO");
    }

    @Test
    void sinInscripcionEnIvaNoSeCobraIvaNiSePermiteFacturaElectronica() {
        when(pacienteRepository.findById(pacienteId)).thenReturn(Optional.of(paciente()));
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(Tenant.builder().id(tenantId).modoIva(ModoIva.NO_APLICA).build());
        when(facturaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaResponse response = facturaService.crear(new FacturaRequest(pacienteId, TipoDte.SIMPLE,
                List.of(new FacturaItemRequest("Consulta", 1, new BigDecimal("40.00")))));
        assertThat(response.iva()).isEqualByComparingTo("0.00");
        assertThat(response.total()).isEqualByComparingTo("40.00");

        Plan conDte = Plan.builder().codigo("CONSULTORIO_PRO").incluyeFacturacionElectronica(true).build();
        when(suscripcionRepository.findByTenantId(tenantId)).thenReturn(Optional.of(
                Suscripcion.builder().plan(conDte).estado(EstadoSuscripcion.ACTIVA).proximaFechaCobro(Instant.now()).build()));
        assertThatThrownBy(() -> facturaService.crear(new FacturaRequest(pacienteId, TipoDte.FE,
                List.of(new FacturaItemRequest("Consulta", 1, new BigDecimal("40.00"))))))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("inscrita en IVA");
    }

    @Test
    void elDesgloseCuadraSiempreAlCentavo() {
        for (String precio : new String[] {"0.01", "1.00", "35.00", "45.50", "99.99", "125.00", "333.33"}) {
            var t = FacturaService.calcular(new BigDecimal(precio), ModoIva.INCLUIDO);
            assertThat(t.subtotal().add(t.iva())).isEqualByComparingTo(t.total());
            assertThat(t.total()).isEqualByComparingTo(precio);
        }
    }
}
