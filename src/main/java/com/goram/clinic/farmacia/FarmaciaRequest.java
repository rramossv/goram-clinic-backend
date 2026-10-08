package com.goram.clinic.farmacia;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Solo https: los vinculos se abren desde el panel y un "javascript:" o un
// http plano no deben poder colarse.
public record FarmaciaRequest(
        @NotBlank @Size(max = 120) String nombre,
        @NotBlank @Size(max = 500)
        @Pattern(regexp = "^https://\\S+$", message = "La direccion debe empezar con https://") String url,
        @Size(max = 500)
        @Pattern(regexp = "^$|^https://\\S*\\{medicamento\\}\\S*$",
                message = "El enlace de busqueda debe empezar con https:// e incluir {medicamento}") String urlBusqueda) {
}
