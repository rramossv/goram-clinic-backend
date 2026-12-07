package com.goram.clinic.clinica;

import com.goram.clinic.tenant.Tenant;
import java.util.UUID;

public record ClinicaResponse(
        UUID id,
        String nombre,
        String nit,
        String nrc,
        String giro,
        String telefono,
        String direccion,
        String tipoPractica,
        String logoImagen,
        String modoIva,
        String pais,
        String zonaHoraria) {

    public static ClinicaResponse from(Tenant tenant) {
        return new ClinicaResponse(
                tenant.getId(),
                tenant.getNombre(),
                tenant.getNit(),
                tenant.getNrc(),
                tenant.getGiro(),
                tenant.getTelefono(),
                tenant.getDireccion(),
                tenant.getTipoPractica().name(),
                tenant.getLogoImagen(),
                tenant.getModoIva().name(),
                tenant.getPais().name(),
                tenant.getZonaHoraria());
    }
}
