package com.goram.clinic.consulta;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.usuario.Rol;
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

    // Las notas clinicas son datos de salud: la recepcion agenda y cobra, pero
    // no lee ni escribe expedientes (CLAUDE.md seccion 8).
    public static void exigirAccesoClinico(String rol) {
        if (Rol.RECEPCIONISTA.name().equals(rol)) {
            throw new ForbiddenException("La recepcion no tiene acceso a las notas clinicas");
        }
    }

    @Transactional
    public ConsultaResponse actualizar(UUID id, ConsultaRequest request) {
        Consulta consulta = consultaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Consulta no encontrada: " + id));
        consulta.setNotas(request.notas());
        consulta.setDiagnostico(request.diagnostico());
        consulta.setReceta(request.receta());
        return ConsultaResponse.from(consultaRepository.save(consulta));
    }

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

        // registrar la consulta es atender la cita
        if (cita.getEstado() != EstadoCita.CANCELADA) {
            cita.setEstado(EstadoCita.COMPLETADA);
            citaRepository.save(cita);
        }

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
