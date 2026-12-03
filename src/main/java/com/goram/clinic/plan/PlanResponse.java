package com.goram.clinic.plan;

import java.math.BigDecimal;
import java.util.UUID;

public record PlanResponse(
        UUID id,
        String codigo,
        String nombre,
        BigDecimal precioMensual,
        boolean incluyeFacturacionElectronica,
        Integer limiteUsuarios,
        Integer limitePacientes,
        Integer limiteDoctores,
        boolean incluyeAgendaEnLinea) {

    public static PlanResponse from(Plan plan) {
        return new PlanResponse(
                plan.getId(),
                plan.getCodigo(),
                plan.getNombre(),
                plan.getPrecioMensual(),
                plan.isIncluyeFacturacionElectronica(),
                plan.getLimiteUsuarios(),
                plan.getLimitePacientes(),
                plan.getLimiteDoctores(),
                plan.isIncluyeAgendaEnLinea());
    }
}
