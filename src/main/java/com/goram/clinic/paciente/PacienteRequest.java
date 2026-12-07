package com.goram.clinic.paciente;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PacienteRequest(
        @NotBlank @Size(max = 255) String nombre,
        @Size(max = 30) String documentoIdentidad,
        LocalDate fechaNacimiento,
        @jakarta.validation.constraints.Pattern(regexp = "[FM]") String sexo,
        @Size(max = 30) String telefono,
        @Email @Size(max = 255) String email,
        @Size(max = 500) String direccion,
        String alergias,
        String antecedentes,
        @jakarta.validation.constraints.Pattern(regexp = "(O|A|B|AB)[+-]") String tipoSangre,
        String medicamentosActuales,
        @Size(max = 255) String tutorNombre) {
}
