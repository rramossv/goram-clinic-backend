package com.goram.clinic.consulta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

// Solo lo que se repite entre pacientes: nunca signos vitales ni datos
// propios de una persona.
public record PlantillaConsultaDatos(
        String motivoConsulta,
        String notas,
        String examenFisico,
        @Valid @Size(max = 10) List<DiagnosticoItem> diagnosticos,
        String diagnostico,
        @Valid @Size(max = 20) List<RecetaItem> recetaItems,
        String indicaciones) {
}
