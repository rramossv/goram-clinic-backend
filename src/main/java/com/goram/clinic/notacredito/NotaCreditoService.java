package com.goram.clinic.notacredito;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.factura.EstadoFactura;
import com.goram.clinic.factura.Factura;
import com.goram.clinic.factura.FacturaRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotaCreditoService {

    private final NotaCreditoRepository notaCreditoRepository;
    private final FacturaRepository facturaRepository;
    private final TenantRepository tenantRepository;

    @Transactional
    public NotaCreditoResponse crear(NotaCreditoRequest request) {
        Factura factura = facturaRepository.findById(request.facturaId())
                .orElseThrow(() -> new NotFoundException("Factura no encontrada: " + request.facturaId()));

        if (factura.getEstado() != EstadoFactura.EMITIDA) {
            throw new ConflictException(
                    "Solo se puede anular una factura EMITIDA (estado actual: " + factura.getEstado() + ")");
        }

        NotaCredito notaCredito = notaCreditoRepository.save(NotaCredito.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .factura(factura)
                .motivo(request.motivo())
                .monto(factura.getTotal())
                .build());

        factura.setEstado(EstadoFactura.ANULADA);
        facturaRepository.save(factura);

        return NotaCreditoResponse.from(notaCredito);
    }

    @Transactional(readOnly = true)
    public List<NotaCreditoResponse> listarPorFactura(UUID facturaId) {
        return notaCreditoRepository.findByFacturaIdOrderByCreadoEnDesc(facturaId).stream()
                .map(NotaCreditoResponse::from)
                .toList();
    }
}
