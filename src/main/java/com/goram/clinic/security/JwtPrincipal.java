package com.goram.clinic.security;

import java.util.UUID;

// Lo que queda en el SecurityContext en cada request autenticado. tenantId es
// null solo para SUPER_ADMIN (usuario del dueno del SaaS, sin clinica asociada).
public record JwtPrincipal(UUID usuarioId, UUID tenantId, String email, String rol) {
}
