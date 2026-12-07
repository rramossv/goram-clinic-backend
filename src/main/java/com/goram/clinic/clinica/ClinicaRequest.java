package com.goram.clinic.clinica;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClinicaRequest(
        @NotBlank @Size(max = 255) String nombre,
        @NotBlank @Size(max = 20) String nit,
        @Size(max = 20) String nrc,
        @Size(max = 255) String giro,
        @Size(max = 30) String telefono,
        @Size(max = 500) String direccion,
        // opcional: si no viene, se conserva el actual
        com.goram.clinic.tenant.ModoIva modoIva,
        // opcional: solo cambia si es una zona del pais de la clinica
        @Size(max = 40) String zonaHoraria) {
}
