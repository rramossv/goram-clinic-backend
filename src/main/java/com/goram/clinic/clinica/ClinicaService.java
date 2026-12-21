package com.goram.clinic.clinica;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.ImagenDataUrl;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClinicaService {

    private final TenantRepository tenantRepository;

    @Transactional(readOnly = true)
    public ClinicaResponse obtener() {
        return ClinicaResponse.from(actual());
    }

    @Transactional
    public ClinicaResponse actualizar(ClinicaRequest request, String rolSolicitante) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador puede modificar los datos de la clínica");
        }
        Tenant tenant = actual();
        String nit = vacioANull(request.nit());
        if (nit != null && tenantRepository.existsByNitAndIdNot(nit.trim(), tenant.getId())) {
            throw new ConflictException("Ya existe otra clínica registrada con el NIT " + nit);
        }
        tenant.setNombre(request.nombre());
        tenant.setNit(nit == null ? null : nit.trim());
        tenant.setNrc(vacioANull(request.nrc()));
        tenant.setGiro(vacioANull(request.giro()));
        tenant.setTelefono(vacioANull(request.telefono()));
        tenant.setDireccion(vacioANull(request.direccion()));
        if (request.modoIva() != null) {
            tenant.setModoIva(request.modoIva());
        }
        if (request.zonaHoraria() != null && tenant.getPais().admite(request.zonaHoraria())) {
            tenant.setZonaHoraria(request.zonaHoraria());
        }
        return ClinicaResponse.from(tenantRepository.save(tenant));
    }

    @Transactional
    public ClinicaResponse actualizarLogo(String logo, String rolSolicitante) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador puede cambiar el logo de la clínica");
        }
        Tenant tenant = actual();
        tenant.setLogoImagen(ImagenDataUrl.validar(logo, "el logo"));
        return ClinicaResponse.from(tenantRepository.save(tenant));
    }

    // tenants no tiene RLS (es la raiz de la jerarquia): se filtra por el
    // tenant del token de forma explicita.
    private Tenant actual() {
        return tenantRepository.findById(TenantContext.getTenantId())
                .orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
