package com.goram.clinic.suscripcion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.pago.wompi.WompiCliente;
import com.goram.clinic.tenancy.TenantContext;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Slf4j
public class WompiController {

    private final WompiCliente wompi;
    private final ConfirmacionPago confirmacion;
    private final CobroAutomatico automatico;
    private final ObjectMapper mapper;

    /**
     * Wompi avisa cada transaccion. Publico (sin sesion) pero firmado: el
     * header wompi_hash es el HMAC-SHA256 del cuerpo exacto con el API Secret.
     * Cruza clinicas, por eso corre como sistema; el pago se busca por su id.
     */
    @PostMapping("/api/v1/pagos/wompi/webhook")
    public ResponseEntity<Void> webhook(@RequestBody byte[] cuerpo,
                                        @RequestHeader(value = "wompi_hash", required = false) String hash) throws IOException {
        if (!wompi.firmaValida(cuerpo, hash)) {
            log.warn("Webhook de Wompi con firma invalida; se ignora ({})", wompi.describirFirma(cuerpo, hash));
            log.info("Webhook Wompi [diagnostico] cuerpo: {}", resumen(cuerpo));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        JsonNode n = mapper.readTree(cuerpo);
        String referencia = n.path("EnlacePago").path("IdentificadorEnlaceComercio").asText("");
        String idTransaccion = n.path("IdTransaccion").asText("");
        String enlaceId = n.path("EnlacePago").path("Id").asText("");
        TenantContext.set(null, true);
        try {
            ConfirmacionPago.Resultado r;
            if (referencia.isBlank() && automatico.esEnlaceRecurrente(enlaceId)) {
                // cargo mensual del cobro automatico: no lleva referencia nuestra, se reconoce por el enlace
                r = automatico.confirmarCargo(enlaceId, idTransaccion);
                log.info("Webhook Wompi: cobro automatico {} transaccion {} -> {}", enlaceId, idTransaccion, r.estado());
            } else {
                r = confirmacion.confirmar(referencia, idTransaccion);
                log.info("Webhook Wompi: pago {} transaccion {} -> {}", referencia, idTransaccion, r.estado());
            }
            if (r.estado() == ConfirmacionPago.Estado.RECHAZADO) {
                // Wompi no documenta el aviso de los cargos recurrentes; se registra si no se reconoce
                log.info("Webhook Wompi [diagnostico] cuerpo: {}", resumen(cuerpo));
            }
        } finally {
            TenantContext.clear();
        }
        return ResponseEntity.ok().build();
    }

    private static String resumen(byte[] cuerpo) {
        String s = new String(cuerpo, java.nio.charset.StandardCharsets.UTF_8).replaceAll("\\s+", " ");
        return s.length() > 3000 ? s.substring(0, 3000) + "…" : s;
    }

    /** El cliente regresa de Wompi a /pago-wompi con los parametros firmados. */
    @PostMapping("/api/v1/suscripciones/wompi/confirmar")
    public ConfirmacionPago.Resultado confirmar(@RequestBody Map<String, String> parametros) {
        if (!confirmacion.regresoValido(parametros)) {
            // sin firma valida no se decide aqui: el webhook lo confirma
            return new ConfirmacionPago.Resultado(ConfirmacionPago.Estado.PENDIENTE,
                    "Estamos confirmando su pago con Wompi. Puede tardar unos minutos.");
        }
        return confirmacion.confirmar(parametros.get("identificadorEnlaceComercio"), parametros.get("idTransaccion"));
    }
}
