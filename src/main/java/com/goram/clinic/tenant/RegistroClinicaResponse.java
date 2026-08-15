package com.goram.clinic.tenant;

import java.util.UUID;

public record RegistroClinicaResponse(
        UUID tenantId,
        String nombreClinica,
        UUID usuarioAdminId,
        String emailAdmin,
        UUID suscripcionId,
        String planCodigo,
        String estadoSuscripcion) {
}
