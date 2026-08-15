package com.goram.clinic.factura;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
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

    // CLAUDE.md seccion 6: el IVA se calcula sobre el monto ANTES de
    // impuesto, no incluido.
    private static final BigDecimal TASA_IVA = new BigDecimal("0.13");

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
                    .orElseThrow(() -> new NotFoundException("No hay suscripcion para esta clinica"));
            if (!suscripcion.getPlan().isIncluyeFacturacionElectronica()) {
                throw new BadRequestException("El plan actual (" + suscripcion.getPlan().getCodigo()
                        + ") no incluye facturacion electronica");
            }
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

        BigDecimal iva = subtotal.multiply(TASA_IVA).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(iva);

        Factura factura = Factura.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .paciente(paciente)
                .tipoDte(tipoDte)
                .subtotal(subtotal)
                .iva(iva)
                .total(total)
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
