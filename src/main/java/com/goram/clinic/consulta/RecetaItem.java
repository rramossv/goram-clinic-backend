package com.goram.clinic.consulta;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Una linea de la receta: "Amoxicilina 500 mg cápsulas" / "1 cápsula" /
// "cada 8 horas" / "por 7 días" / "tomar con alimentos".
public record RecetaItem(
        @NotBlank @Size(max = 200) String medicamento,
        @Size(max = 120) String dosis,
        @Size(max = 120) String frecuencia,
        @Size(max = 120) String duracion,
        @Size(max = 300) String indicaciones) {
}
