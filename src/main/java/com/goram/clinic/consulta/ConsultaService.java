package com.goram.clinic.consulta;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConsultaService {

    private final ConsultaRepository consultaRepository;
    private final CitaRepository citaRepository;
    private final TenantRepository tenantRepository;

    @Transactional
    public ConsultaResponse crear(ConsultaRequest request) {
        Cita cita = citaRepository.findById(request.citaId())
                .orElseThrow(() -> new NotFoundException("Cita no encontrada: " + request.citaId()));

        if (consultaRepository.existsByCitaId(cita.getId())) {
            throw new ConflictException("Ya existe una consulta registrada para esta cita");
        }

        Consulta consulta = Consulta.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .cita(cita)
                .notas(request.notas())
                .diagnostico(request.diagnostico())
                .receta(request.receta())
                .build();

        return ConsultaResponse.from(consultaRepository.save(consulta));
    }

    @Transactional(readOnly = true)
    public ConsultaResponse obtener(UUID id) {
        return consultaRepository.findById(id)
                .map(ConsultaResponse::from)
                .orElseThrow(() -> new NotFoundException("Consulta no encontrada: " + id));
    }

    @Transactional(readOnly = true)
    public ConsultaResponse obtenerPorCita(UUID citaId) {
        return consultaRepository.findByCitaId(citaId)
                .map(ConsultaResponse::from)
                .orElseThrow(() -> new NotFoundException("No hay consulta registrada para la cita: " + citaId));
    }
}
