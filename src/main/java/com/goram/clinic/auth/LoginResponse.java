package com.goram.clinic.auth;

import java.util.UUID;

public record LoginResponse(
        String token,
        String tokenType,
        long expiraEnMinutos,
        UUID usuarioId,
        UUID tenantId,
        String rol,
        String email,
        String nombre,
        boolean atiendePacientes,
        String tipoPractica,
        String clinicaNombre,
        String pais,
        String zonaHoraria) {
}
