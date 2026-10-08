package com.goram.clinic.servicio;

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
public class ServicioService {

    private final ServicioRepository servicioRepository;
    private final TenantRepository tenantRepository;

    @Transactional(readOnly = true)
    public List<ServicioResponse> listar() {
        return servicioRepository.findAllByOrderByNombreAsc().stream().map(ServicioResponse::from).toList();
    }

    @Transactional
    public ServicioResponse crear(ServicioRequest request, String rol) {
        exigirAdmin(rol);
        Servicio servicio = Servicio.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .nombre(request.nombre().trim())
                .precio(request.precio())
                .build();
        return ServicioResponse.from(servicioRepository.save(servicio));
    }

    @Transactional
    public ServicioResponse actualizar(UUID id, ServicioRequest request, String rol) {
        exigirAdmin(rol);
        Servicio servicio = buscar(id);
        servicio.setNombre(request.nombre().trim());
        servicio.setPrecio(request.precio());
        return ServicioResponse.from(servicioRepository.save(servicio));
    }

    @Transactional
    public ServicioResponse cambiarActivo(UUID id, boolean activo, String rol) {
        exigirAdmin(rol);
        Servicio servicio = buscar(id);
        servicio.setActivo(activo);
        return ServicioResponse.from(servicioRepository.save(servicio));
    }

    private Servicio buscar(UUID id) {
        return servicioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Servicio no encontrado: " + id));
    }

    private static void exigirAdmin(String rol) {
        if (!Rol.ADMIN_CLINICA.name().equals(rol)) {
            throw new ForbiddenException("Solo un administrador puede modificar los servicios y tarifas");
        }
    }
}
