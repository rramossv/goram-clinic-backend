package com.goram.clinic.paciente;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PacienteResponse(
        UUID id,
        String nombre,
        String documentoIdentidad,
        LocalDate fechaNacimiento,
        String sexo,
        String telefono,
        String email,
        String direccion,
        String alergias,
        String antecedentes,
        String tipoSangre,
        String medicamentosActuales,
        boolean activo,
        Instant creadoEn,
        String tutorNombre) {

    public static PacienteResponse from(Paciente paciente) {
        return new PacienteResponse(
                paciente.getId(),
                paciente.getNombre(),
                paciente.getDocumentoIdentidad(),
                paciente.getFechaNacimiento(),
                paciente.getSexo(),
                paciente.getTelefono(),
                paciente.getEmail(),
                paciente.getDireccion(),
                paciente.getAlergias(),
                paciente.getAntecedentes(),
                paciente.getTipoSangre(),
                paciente.getMedicamentosActuales(),
                paciente.isActivo(),
                paciente.getCreadoEn(),
                paciente.getTutorNombre());
    }
}
