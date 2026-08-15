package com.goram.clinic.dte;

public record ResultadoEmisionDte(
        boolean exitoso,
        String codigoGeneracion,
        String numeroControl,
        String selloRecepcion,
        String jsonEnviado,
        String jsonRespuesta,
        String mensaje) {
}
