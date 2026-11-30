package com.goram.clinic.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.pago.wompi.WompiCliente;
import com.goram.clinic.tenancy.TenantContext;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

// Cobro con Wompi de punta a punta, contra la base real: el pago nace
// PENDIENTE con su enlace, solo un webhook firmado y verificado con Wompi lo
// confirma, y el precio especial de la clinica es lo que se cobra. Las
// llamadas HTTP a Wompi se reemplazan; la firma HMAC es la real.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "pagos.simulados=false", "wompi.app-id=app-de-prueba", "wompi.api-secret=secreto-de-prueba",
        "superadmin.email=dueno@wompi-test.sv", "superadmin.password=ClaveLarga12345"})
@AutoConfigureMockMvc
@org.junit.jupiter.api.TestInstance(org.junit.jupiter.api.TestInstance.Lifecycle.PER_CLASS)
class WompiPagoTest {

    private static final String SECRETO = "secreto-de-prueba";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoSpyBean
    private WompiCliente wompi;

    private final List<UUID> tenants = new ArrayList<>();

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            for (UUID id : tenants) {
                jdbcTemplate.update("DELETE FROM movimientos_billetera WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM referidos WHERE tenant_id = ? OR referido_tenant_id = ?", id, id);
            }
            for (UUID id : tenants.reversed()) {
                jdbcTemplate.update("DELETE FROM auditoria WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM pagos WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM usuarios WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM suscripciones WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", id);
            }
            tenants.clear();
        } finally {
            TenantContext.clear();
        }
    }

    // el super admin se crea una vez al arrancar: se borra al final de todas las pruebas
    @org.junit.jupiter.api.AfterAll
    void borrarDueno() {
        TenantContext.set(null, true);
        try {
            jdbcTemplate.update("DELETE FROM usuarios WHERE email = 'dueno@wompi-test.sv'");
        } finally {
            TenantContext.clear();
        }
    }

    private String registrar(String nombre, String nit, String email) throws Exception {
        String cuerpo = """
                {"nombreClinica":"%s","nit":"%s","nombreAdmin":"Dra. Test","emailAdmin":"%s",
                 "password":"password123","planCodigo":"CONSULTORIO","codigoReferido":null}"""
                .formatted(nombre, nit, email);
        String json = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenants.add(UUID.fromString(objectMapper.readTree(json).get("tenantId").asText()));
        return token(email, "password123");
    }

    private String token(String email, String clave) throws Exception {
        String json = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, clave)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("token").asText();
    }

    private JsonNode json(org.springframework.test.web.servlet.RequestBuilder r) throws Exception {
        return objectMapper.readTree(mockMvc.perform(r).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode pagar(String token) throws Exception {
        return json(post("/api/v1/suscripciones/pagar").header("Authorization", "Bearer " + token));
    }

    private JsonNode actual(String token) throws Exception {
        return json(get("/api/v1/suscripciones/actual").header("Authorization", "Bearer " + token));
    }

    private static String firma(String datos) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRETO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
    }

    private int webhook(String pagoId, String idTransaccion, String hash) throws Exception {
        String cuerpo = """
                {"IdCuenta":"x","Monto":25.0,"IdTransaccion":"%s","ResultadoTransaccion":"ExitosaAprobada","EsProductiva":true,
                 "EnlacePago":{"Id":77,"IdentificadorEnlaceComercio":"%s","NombreProducto":"Suscripcion"}}""".formatted(idTransaccion, pagoId);
        return mockMvc.perform(post("/api/v1/pagos/wompi/webhook").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                        .header("wompi_hash", hash == null ? firma(cuerpo) : hash))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void precioEspecialEnlaceYWebhookFirmadoActivanLaClinica() throws Exception {
        doReturn(new WompiCliente.Enlace("77", "https://lk.wompi.sv/prueba")).when(wompi).crearEnlace(any(), any(), any(), any(), any());
        String ana = registrar("Consultorio Ana Wompi", "06142000000991", "ana@wompi-test.sv");

        // GoRam le deja la mensualidad en $25 a esta clinica
        String dueno = token("dueno@wompi-test.sv", "ClaveLarga12345");
        JsonNode clinica = json(post("/api/v1/admin/clinicas/" + tenants.get(0) + "/precio-especial").header("Authorization", "Bearer " + dueno)
                .contentType(MediaType.APPLICATION_JSON).content("{\"monto\":25}"));
        assertThat(clinica.get("precioMensual").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(clinica.get("precioEspecial").asBoolean()).isTrue();
        assertThat(actual(ana).get("precioMensual").decimalValue()).isEqualByComparingTo("25.00");

        // pagar no cobra todavia: crea el enlace por $25 y lo reutiliza
        JsonNode pago = pagar(ana);
        assertThat(pago.get("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(pago.get("monto").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(pago.get("enlacePago").asText()).isEqualTo("https://lk.wompi.sv/prueba");
        String pagoId = pago.get("id").asText();
        assertThat(pagar(ana).get("id").asText()).isEqualTo(pagoId);
        assertThat(actual(ana).get("requierePago").asBoolean()).isTrue();

        // un aviso sin firma valida no activa nada
        assertThat(webhook(pagoId, "tx-1", "firma-falsa")).isEqualTo(401);
        assertThat(actual(ana).get("requierePago").asBoolean()).isTrue();

        // firmado y confirmado con Wompi: aprobada, real y por el monto exacto
        doReturn(new WompiCliente.Transaccion("tx-1", true, true, new BigDecimal("25.00"))).when(wompi).consultar("tx-1");
        assertThat(webhook(pagoId, "tx-1", null)).isEqualTo(200);
        JsonNode activa = actual(ana);
        assertThat(activa.get("requierePago").asBoolean()).isFalse();
        assertThat(activa.get("estado").asText()).isEqualTo("ACTIVA");
        String proxima = activa.get("proximaFechaCobro").asText();

        // Wompi reintenta el aviso: no se activa dos veces
        assertThat(webhook(pagoId, "tx-1", null)).isEqualTo(200);
        assertThat(actual(ana).get("proximaFechaCobro").asText()).isEqualTo(proxima);

        // cambiar de plan quita el precio pactado
        json(post("/api/v1/suscripciones/cambiar-plan").header("Authorization", "Bearer " + ana)
                .contentType(MediaType.APPLICATION_JSON).content("{\"planCodigo\":\"CONSULTORIO_PRO\"}"));
        assertThat(actual(ana).get("precioMensual").decimalValue()).isEqualByComparingTo("40.00");
    }

    private int webhookRecurrente(String enlaceId, String idTransaccion) throws Exception {
        String cuerpo = """
                {"IdCuenta":"x","Monto":30.0,"IdTransaccion":"%s","ResultadoTransaccion":"ExitosaAprobada","EsProductiva":true,
                 "EnlacePago":{"Id":"%s","IdentificadorEnlaceComercio":null,"NombreProducto":"GoRam Clinic"}}""".formatted(idTransaccion, enlaceId);
        return mockMvc.perform(post("/api/v1/pagos/wompi/webhook").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                        .header("wompi_hash", firma(cuerpo)))
                .andReturn().getResponse().getStatus();
    }

    private JsonNode cobroAutomatico(String token) throws Exception {
        return json(get("/api/v1/suscripciones/cobro-automatico").header("Authorization", "Bearer " + token));
    }

    @Test
    void clinicaNuevaPoneSuTarjetaUnaVezYElPrimerCargoLaActiva() throws Exception {
        doReturn(new WompiCliente.Enlace("rec-d", "https://s.wompi.sv/recd")).when(wompi)
                .crearRecurrente(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any());
        String dani = registrar("Consultorio Dani Wompi", "06142000000994", "dani@wompi-test.sv");
        assertThat(actual(dani).get("requierePago").asBoolean()).isTrue();

        // recien registrada, sin pagar: el dia de cobro es hoy
        JsonNode activo = json(post("/api/v1/suscripciones/cobro-automatico").header("Authorization", "Bearer " + dani));
        int hoy = Math.min(java.time.LocalDate.now(java.time.ZoneId.of("America/El_Salvador")).getDayOfMonth(), 28);
        assertThat(activo.get("dia").asInt()).isEqualTo(hoy);
        assertThat(activo.get("url").asText()).isEqualTo("https://s.wompi.sv/recd");

        // afiliada pero sin cobro todavia: sigue bloqueada
        doReturn(1).when(wompi).suscritosRecurrente("rec-d");
        assertThat(cobroAutomatico(dani).get("afiliado").asBoolean()).isTrue();
        assertThat(actual(dani).get("requierePago").asBoolean()).isTrue();

        // primer cargo verificado: activa por un mes
        doReturn(new WompiCliente.Transaccion("rtx-d1", true, true, new BigDecimal("30.00"))).when(wompi).consultar("rtx-d1");
        assertThat(webhookRecurrente("rec-d", "rtx-d1")).isEqualTo(200);
        JsonNode despues = actual(dani);
        assertThat(despues.get("requierePago").asBoolean()).isFalse();
        assertThat(despues.get("estado").asText()).isEqualTo("ACTIVA");
        assertThat(java.time.Instant.parse(despues.get("proximaFechaCobro").asText()))
                .isAfter(java.time.Instant.now().plus(27, java.time.temporal.ChronoUnit.DAYS));
    }

    @Test
    void cobroAutomaticoRenuevaCadaMesSoloConCargosVerificados() throws Exception {
        doReturn(new WompiCliente.Enlace("55", "https://lk.wompi.sv/primero")).when(wompi).crearEnlace(any(), any(), any(), any(), any());
        doReturn(new WompiCliente.Enlace("rec-1", "https://s.wompi.sv/rec1")).when(wompi)
                .crearRecurrente(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any());
        String caro = registrar("Clinica Caro Wompi", "06142000000993", "caro@wompi-test.sv");

        // primer mes pagado con enlace normal
        String pagoId = pagar(caro).get("id").asText();
        doReturn(new WompiCliente.Transaccion("tx-c1", true, true, new BigDecimal("30.00"))).when(wompi).consultar("tx-c1");
        assertThat(webhook(pagoId, "tx-c1", null)).isEqualTo(200);
        java.time.Instant vence = java.time.Instant.parse(actual(caro).get("proximaFechaCobro").asText());

        // se activa: enlace propio por su mensualidad y su dia de cobro
        JsonNode activo = json(post("/api/v1/suscripciones/cobro-automatico").header("Authorization", "Bearer " + caro));
        assertThat(activo.get("activo").asBoolean()).isTrue();
        assertThat(activo.get("afiliado").asBoolean()).isFalse();
        assertThat(activo.get("url").asText()).isEqualTo("https://s.wompi.sv/rec1");
        assertThat(activo.get("monto").decimalValue()).isEqualByComparingTo("30.00");
        int dia = Math.min(vence.atZone(java.time.ZoneId.of("America/El_Salvador")).getDayOfMonth(), 28);
        assertThat(activo.get("dia").asInt()).isEqualTo(dia);
        org.mockito.Mockito.verify(wompi).crearRecurrente(any(), eq(new BigDecimal("30.00")), eq(dia), any());

        // la clinica se afilia en Wompi
        doReturn(1).when(wompi).suscritosRecurrente("rec-1");
        assertThat(cobroAutomatico(caro).get("afiliado").asBoolean()).isTrue();

        // cargo de otro monto: no renueva
        doReturn(new WompiCliente.Transaccion("rtx-0", true, true, new BigDecimal("1.00"))).when(wompi).consultar("rtx-0");
        assertThat(webhookRecurrente("rec-1", "rtx-0")).isEqualTo(200);
        assertThat(actual(caro).get("proximaFechaCobro").asText()).isEqualTo(vence.toString());

        // cargo mensual verificado: un mes de calendario mas desde su fecha
        doReturn(new WompiCliente.Transaccion("rtx-1", true, true, new BigDecimal("30.00"))).when(wompi).consultar("rtx-1");
        assertThat(webhookRecurrente("rec-1", "rtx-1")).isEqualTo(200);
        java.time.Instant esperado = vence.atZone(java.time.ZoneId.of("America/El_Salvador")).plusMonths(1).toInstant();
        assertThat(java.time.Instant.parse(actual(caro).get("proximaFechaCobro").asText())).isEqualTo(esperado);

        // Wompi reintenta el aviso: no se renueva dos veces
        assertThat(webhookRecurrente("rec-1", "rtx-1")).isEqualTo(200);
        assertThat(java.time.Instant.parse(actual(caro).get("proximaFechaCobro").asText())).isEqualTo(esperado);

        // cambiar de plan desactiva el enlace (cobraria el monto anterior)
        doReturn(false).when(wompi).desactivarRecurrente("rec-1");
        json(post("/api/v1/suscripciones/cambiar-plan").header("Authorization", "Bearer " + caro)
                .contentType(MediaType.APPLICATION_JSON).content("{\"planCodigo\":\"CONSULTORIO_PRO\"}"));
        org.mockito.Mockito.verify(wompi).desactivarRecurrente("rec-1");
        JsonNode despues = cobroAutomatico(caro);
        assertThat(despues.get("activo").asBoolean()).isFalse();
        assertThat(despues.get("mensualidad").decimalValue()).isEqualByComparingTo("40.00");

        // y un cargo tardio del enlace viejo ya no se reconoce
        assertThat(webhookRecurrente("rec-1", "rtx-2")).isEqualTo(200);
        assertThat(java.time.Instant.parse(actual(caro).get("proximaFechaCobro").asText())).isEqualTo(esperado);
    }

    @Test
    void elRegresoFirmadoSoloConfirmaSiWompiDiceQueEsRealYPorElMonto() throws Exception {
        doReturn(new WompiCliente.Enlace("88", "https://lk.wompi.sv/otro")).when(wompi).crearEnlace(any(), any(), any(), any(), any());
        String beto = registrar("Clinica Beto Wompi", "06142000000992", "beto@wompi-test.sv");
        String pagoId = pagar(beto).get("id").asText();

        String hash = firma(pagoId + "tx-9" + "88" + "30.00");
        String regreso = """
                {"identificadorEnlaceComercio":"%s","idTransaccion":"tx-9","idEnlace":"88","monto":"30.00","hash":"%s"}""".formatted(pagoId, hash);

        // sin firma valida se espera al webhook
        JsonNode sinFirma = json(post("/api/v1/suscripciones/wompi/confirmar").header("Authorization", "Bearer " + beto)
                .contentType(MediaType.APPLICATION_JSON).content(regreso.replace(hash, "0000")));
        assertThat(sinFirma.get("estado").asText()).isEqualTo("PENDIENTE");

        // transaccion de prueba (modo desarrollo de Wompi): no se acepta en produccion
        doReturn(new WompiCliente.Transaccion("tx-9", true, false, new BigDecimal("30.00"))).when(wompi).consultar("tx-9");
        JsonNode prueba = json(post("/api/v1/suscripciones/wompi/confirmar").header("Authorization", "Bearer " + beto)
                .contentType(MediaType.APPLICATION_JSON).content(regreso));
        assertThat(prueba.get("estado").asText()).isEqualTo("RECHAZADO");

        // monto distinto: no se activa
        doReturn(new WompiCliente.Transaccion("tx-9", true, true, new BigDecimal("1.00"))).when(wompi).consultar("tx-9");
        JsonNode otroMonto = json(post("/api/v1/suscripciones/wompi/confirmar").header("Authorization", "Bearer " + beto)
                .contentType(MediaType.APPLICATION_JSON).content(regreso));
        assertThat(otroMonto.get("estado").asText()).isEqualTo("RECHAZADO");
        assertThat(actual(beto).get("requierePago").asBoolean()).isTrue();

        // todo en orden: queda activa
        doReturn(new WompiCliente.Transaccion("tx-9", true, true, new BigDecimal("30"))).when(wompi).consultar("tx-9");
        JsonNode ok = json(post("/api/v1/suscripciones/wompi/confirmar").header("Authorization", "Bearer " + beto)
                .contentType(MediaType.APPLICATION_JSON).content(regreso));
        assertThat(ok.get("estado").asText()).isEqualTo("CONFIRMADO");
        assertThat(actual(beto).get("requierePago").asBoolean()).isFalse();
    }
}
