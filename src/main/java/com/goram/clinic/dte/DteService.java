package com.goram.clinic.dte;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.factura.EstadoFactura;
import com.goram.clinic.factura.Factura;
import com.goram.clinic.factura.FacturaRepository;
import com.goram.clinic.factura.TipoDte;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DteService {

    private final FacturaRepository facturaRepository;
    private final DocumentoDteRepository documentoDteRepository;
    private final TenantRepository tenantRepository;
    private final EmisorDTE emisorDTE;

    @Transactional
    public DocumentoDteResponse emitir(UUID facturaId) {
        Factura factura = facturaRepository.findById(facturaId)
                .orElseThrow(() -> new NotFoundException("Factura no encontrada: " + facturaId));

        if (factura.getTipoDte() != TipoDte.FE) {
            throw new BadRequestException("Solo facturas tipo FE requieren emision de DTE");
        }
        if (factura.getEstado() != EstadoFactura.PENDIENTE) {
            throw new ConflictException("La factura ya fue procesada (estado actual: " + factura.getEstado() + ")");
        }

        ResultadoEmisionDte resultado = emisorDTE.emitir(factura);

        DocumentoTributarioElectronico documento = documentoDteRepository.save(DocumentoTributarioElectronico.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .factura(factura)
                .codigoGeneracion(resultado.codigoGeneracion())
                .numeroControl(resultado.numeroControl())
                .selloRecepcion(resultado.selloRecepcion())
                .estado(resultado.exitoso() ? EstadoDte.ACEPTADO : EstadoDte.RECHAZADO)
                .jsonEnviado(resultado.jsonEnviado())
                .jsonRespuesta(resultado.jsonRespuesta())
                .build());

        factura.setEstado(resultado.exitoso() ? EstadoFactura.EMITIDA : EstadoFactura.RECHAZADA);
        facturaRepository.save(factura);

        return DocumentoDteResponse.from(documento);
    }

    @Transactional(readOnly = true)
    public DocumentoDteResponse obtenerPorFactura(UUID facturaId) {
        return documentoDteRepository.findByFacturaId(facturaId)
                .map(DocumentoDteResponse::from)
                .orElseThrow(() -> new NotFoundException("No hay documento DTE para la factura: " + facturaId));
    }
}
