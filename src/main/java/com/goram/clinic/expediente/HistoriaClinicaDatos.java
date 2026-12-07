package com.goram.clinic.expediente;

import java.time.Instant;

/** Lo que se lee y se guarda de la historia clinica (todos los apartados son texto libre). */
public record HistoriaClinicaDatos(
        String heredofamiliares,
        String personalesPatologicos,
        String personalesNoPatologicos,
        String ginecoObstetricos,
        String padecimientoActual,
        String interrogatorioSistemas,
        String exploracionFisica,
        String estudiosPrevios,
        String diagnosticos,
        String planTratamiento,
        String pronostico,
        Instant actualizadaEn,
        String actualizadaPorNombre) {
}
