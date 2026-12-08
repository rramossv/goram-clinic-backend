package com.goram.clinic.tenant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegistroClinicaRequest(
        @NotBlank @Size(max = 255) String nombreClinica,
        @NotBlank @Size(max = 20) String nit,
        @Size(max = 20) String nrc,
        @Size(max = 255) String giro,
        @NotBlank @Size(max = 255) String nombreAdmin,
        @NotBlank @Email @Size(max = 255) String emailAdmin,
        // obligatoria salvo al registrarse con Google o Apple
        @Size(min = 8, max = 100) String password,
        @NotBlank String planCodigo,
        // opcionales: si faltan, se registra como CLINICA (comportamiento previo)
        TipoPractica tipoPractica,
        Boolean adminAtiendePacientes,
        // del enlace de invitacion de otra clinica (programa de referidos)
        @Size(max = 12) String codigoReferido,
        // opcional: si falta, El Salvador (comportamiento previo)
        Pais pais,
        // opcional: solo Mexico tiene varias; si falta o no es del pais, la del pais
        @Size(max = 40) String zonaHoraria,
        // "Continuar con Google / Apple": el correo sale del token verificado
        com.goram.clinic.auth.social.IdentidadSocialService.Proveedor proveedorSocial,
        String idTokenSocial) {
}
