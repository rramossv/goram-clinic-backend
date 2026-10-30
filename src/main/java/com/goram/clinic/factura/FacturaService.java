package com.goram.clinic.factura;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.tenant.ModoIva;
import com.goram.clinic.tenant.Tenant;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FacturaService {

    private static final BigDecimal TASA_IVA = new BigDecimal("0.13");
    private static final BigDecimal UNO_MAS_IVA = BigDecimal.ONE.add(TASA_IVA);

    /** Base sin IVA, IVA y total de una venta. */
    public record Totales(BigDecimal subtotal, BigDecimal iva, BigDecimal total) {
    }

    /**
     * suma: lo que dan los precios de lista por sus cantidades. Con IVA
     * agregado el 13 % se calcula sobre la base (CLAUDE.md seccion 6); con IVA
     * incluido se desglosa del total, que no cambia.
     */
    public static Totales calcular(BigDecimal suma, ModoIva modo) {
        BigDecimal s = suma.setScale(2, RoundingMode.HALF_UP);
        return switch (modo) {
            case AGREGADO -> {
                BigDecimal iva = s.multiply(TASA_IVA).setScale(2, RoundingMode.HALF_UP);
                yield new Totales(s, iva, s.add(iva));
            }
            case INCLUIDO -> {
                BigDecimal base = s.divide(UNO_MAS_IVA, 2, RoundingMode.HALF_UP);
                yield new Totales(base, s.subtract(base), s);
            }
            case NO_APLICA -> new Totales(s, BigDecimal.ZERO.setScale(2), s);
        };
    }

    private final FacturaRepository facturaRepository;
    private final PacienteRepository pacienteRepository;
    private final TenantRepository tenantRepository;
    private final SuscripcionRepository suscripcionRepository;

    @Transactional
    public FacturaResponse crear(FacturaRequest request) {
        Paciente paciente = pacienteRepository.findById(request.pacienteId())
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + request.pacienteId()));

        TipoDte tipoDte = request.tipoDte() != null ? request.tipoDte() : TipoDte.SIMPLE;

        if (tipoDte == TipoDte.FE) {
            Suscripcion suscripcion = suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                    .orElseThrow(() -> new NotFoundException("No hay suscripción para esta clínica"));
            if (!suscripcion.getPlan().isIncluyeFacturacionElectronica()) {
                throw new BadRequestException("El plan actual (" + suscripcion.getPlan().getCodigo()
                        + ") no incluye facturacion electronica");
            }
        }

        Tenant tenant = tenantRepository.getReferenceById(TenantContext.getTenantId());
        ModoIva modoIva = tenant.getModoIva() != null ? tenant.getModoIva() : ModoIva.INCLUIDO;
        if (tipoDte == TipoDte.FE && modoIva == ModoIva.NO_APLICA) {
            throw new BadRequestException("Para emitir factura electrónica la clínica debe estar inscrita en IVA. Cámbielo en Configuración.");
        }

        List<FacturaItem> items = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (FacturaItemRequest itemRequest : request.items()) {
            BigDecimal subtotalItem = itemRequest.precioUnitario()
                    .multiply(BigDecimal.valueOf(itemRequest.cantidad()))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(subtotalItem);
            items.add(FacturaItem.builder()
                    .descripcion(itemRequest.descripcion())
                    .cantidad(itemRequest.cantidad())
                    .precioUnitario(itemRequest.precioUnitario())
                    .subtotal(subtotalItem)
                    .build());
        }

        Totales totales = calcular(subtotal, modoIva);

        Factura factura = Factura.builder()
                .tenant(tenant)
                .modoIva(modoIva)
                .paciente(paciente)
                .tipoDte(tipoDte)
                .subtotal(totales.subtotal())
                .iva(totales.iva())
                .total(totales.total())
                // SIMPLE no se transmite a Hacienda: queda emitida de inmediato.
                // FE necesita el paso adicional de emision (ver EmisorDTE).
                .estado(tipoDte == TipoDte.SIMPLE ? EstadoFactura.EMITIDA : EstadoFactura.PENDIENTE)
                .build();

        items.forEach(item -> item.setFactura(factura));
        factura.setItems(items);

        return FacturaResponse.from(facturaRepository.save(factura));
    }

    @Transactional(readOnly = true)
    public List<FacturaResponse> listar() {
        return facturaRepository.findAllByOrderByCreadoEnDesc().stream()
                .map(FacturaResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public FacturaResponse obtener(UUID id) {
        return facturaRepository.findById(id)
                .map(FacturaResponse::from)
                .orElseThrow(() -> new NotFoundException("Factura no encontrada: " + id));
    }
}
