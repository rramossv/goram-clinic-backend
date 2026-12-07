package com.goram.clinic.consulta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Los rangos solo descartan errores de digitacion (una presion de 1200), no
// juzgan si el valor es clinicamente normal: eso lo marca la interfaz.
public record ConsultaRequest(
        @NotNull UUID citaId,
        String motivoConsulta,
        String notas,
        String examenFisico,
        @Min(40) @Max(300) Short presionSistolica,
        @Min(20) @Max(200) Short presionDiastolica,
        @Min(20) @Max(250) Short frecuenciaCardiaca,
        @Min(4) @Max(80) Short frecuenciaRespiratoria,
        @DecimalMin("30.0") @DecimalMax("45.0") BigDecimal temperatura,
        @Min(40) @Max(100) Short saturacionO2,
        @DecimalMin("0.3") @DecimalMax("400") BigDecimal pesoKg,
        @DecimalMin("20") @DecimalMax("250") BigDecimal tallaCm,
        @Min(10) @Max(1500) Short glucosaMgDl,
        @Valid @Size(max = 10) List<DiagnosticoItem> diagnosticos,
        String diagnostico,
        @Valid @Size(max = 20) List<RecetaItem> recetaItems,
        String receta,
        String indicaciones,
        LocalDate proximoControl,
        String pronostico) {
}
