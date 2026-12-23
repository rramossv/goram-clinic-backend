package com.goram.clinic.tenant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegistroClinicaRequest(
        // en la prueba gratis puede venir vacio: se arma "Consultorio <nombre>"
        @Size(max = 255) String nombreClinica,
        // opcional: en El Salvador ya no se pide al registrarse
        @Size(max = 20) String nit,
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
        String idTokenSocial,
        // llego por la campana (/prueba o ?trial=7): 7 dias gratis sin tarjeta
        Boolean prueba,
        // obligatorio en la prueba: GoRam le da seguimiento por telefono/WhatsApp
        @Size(max = 30) String telefono,
        // Meta: id del evento StartTrial del navegador (el servidor manda el mismo para no contarlo doble)
        @Size(max = 64) String metaEventId,
        // cookies _fbp y _fbc del navegador
        @Size(max = 255) String fbp,
        @Size(max = 500) String fbc,
        // utm_source=...&utm_campaign=... con que llego
        @Size(max = 500) String origen,
        // id al azar de la visita al formulario: une los pasos del embudo de registro
        @Size(max = 64) String intento) {

    /** Registro por el flujo normal (paga antes de entrar): demo, pruebas y codigo previo. */
    public RegistroClinicaRequest(String nombreClinica, String nit, String nrc, String giro, String nombreAdmin,
                                  String emailAdmin, String password, String planCodigo, TipoPractica tipoPractica,
                                  Boolean adminAtiendePacientes, String codigoReferido, Pais pais, String zonaHoraria,
                                  com.goram.clinic.auth.social.IdentidadSocialService.Proveedor proveedorSocial,
                                  String idTokenSocial) {
        this(nombreClinica, nit, nrc, giro, nombreAdmin, emailAdmin, password, planCodigo, tipoPractica,
                adminAtiendePacientes, codigoReferido, pais, zonaHoraria, proveedorSocial, idTokenSocial, null, null,
                null, null, null, null, null);
    }
}
