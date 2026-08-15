package com.goram.clinic.dte;

import com.goram.clinic.factura.Factura;
import java.util.UUID;
import org.springframework.stereotype.Component;

// Activo mientras no haya certificado de firma digital de Hacienda ni
// integracion con un proveedor DTE (Facxi/Digifact/etc). Siempre aprueba
// la emision con un sello de recepcion falso.
@Component
public class EmisorDTESimulado implements EmisorDTE {

    @Override
    public ResultadoEmisionDte emitir(Factura factura) {
        String codigoGeneracion = UUID.randomUUID().toString().toUpperCase();
        String numeroControl = "DTE-01-00000000-" + String.format("%015d", Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1_000_000_000_000_000L));
        String selloRecepcion = "SIMULADO-" + UUID.randomUUID();

        // Representacion simplificada, NO es el esquema JSON oficial de la
        // DGII -- solo captura datos clave para trazabilidad mientras no hay
        // integracion real.
        String jsonEnviado = String.format(
                "{\"codigoGeneracion\":\"%s\",\"numeroControl\":\"%s\",\"total\":%s,\"pacienteId\":\"%s\"}",
                codigoGeneracion, numeroControl, factura.getTotal(), factura.getPaciente().getId());
        String jsonRespuesta = String.format(
                "{\"estado\":\"PROCESADO\",\"selloRecibido\":\"%s\",\"simulado\":true}", selloRecepcion);

        return new ResultadoEmisionDte(true, codigoGeneracion, numeroControl, selloRecepcion,
                jsonEnviado, jsonRespuesta, "DTE simulado aprobado (sin conexion real a Hacienda)");
    }

    @Override
    public String nombre() {
        return "SIMULADO";
    }
}
