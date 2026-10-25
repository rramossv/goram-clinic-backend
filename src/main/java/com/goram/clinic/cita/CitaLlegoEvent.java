package com.goram.clinic.cita;

import java.util.UUID;

/** Un paciente paso a sala de espera; marcadoPor = quien lo registro. */
public record CitaLlegoEvent(UUID citaId, UUID tenantId, UUID marcadoPor) {
}
