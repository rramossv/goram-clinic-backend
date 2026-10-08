package com.goram.clinic.farmacia;

import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FarmaciaService {

    private final FarmaciaRepository farmaciaRepository;
    private final TenantRepository tenantRepository;

    @Transactional(readOnly = true)
    public List<FarmaciaResponse> listar() {
        return farmaciaRepository.findAllByOrderByNombreAsc().stream().map(FarmaciaResponse::from).toList();
    }

    @Transactional
    public FarmaciaResponse crear(FarmaciaRequest request, String rol) {
        exigirAdmin(rol);
        Farmacia farmacia = Farmacia.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .nombre(request.nombre().trim())
                .url(request.url().trim())
                .urlBusqueda(vacioANull(request.urlBusqueda()))
                .build();
        return FarmaciaResponse.from(farmaciaRepository.save(farmacia));
    }

    @Transactional
    public FarmaciaResponse actualizar(UUID id, FarmaciaRequest request, String rol) {
        exigirAdmin(rol);
        Farmacia farmacia = buscar(id);
        farmacia.setNombre(request.nombre().trim());
        farmacia.setUrl(request.url().trim());
        farmacia.setUrlBusqueda(vacioANull(request.urlBusqueda()));
        return FarmaciaResponse.from(farmaciaRepository.save(farmacia));
    }

    @Transactional
    public void eliminar(UUID id, String rol) {
        exigirAdmin(rol);
        farmaciaRepository.delete(buscar(id));
    }

    private Farmacia buscar(UUID id) {
        return farmaciaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Farmacia no encontrada: " + id));
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static void exigirAdmin(String rol) {
        if (!Rol.ADMIN_CLINICA.name().equals(rol)) {
            throw new ForbiddenException("Solo un administrador puede modificar la lista de farmacias");
        }
    }
}
