package com.goram.clinic.usuario;

import jakarta.validation.constraints.Size;

public record PerfilProfesionalRequest(
        @Size(max = 120) String especialidad,
        @Size(max = 20) String jvpm,
        String firmaImagen,
        String selloImagen) {
}
