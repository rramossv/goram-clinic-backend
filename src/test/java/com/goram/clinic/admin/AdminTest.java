package com.goram.clinic.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// El panel del dueño de GoRam: solo el super admin entra; un pago manual
// activa a una clinica que no podia trabajar; la suspension manual impide
// el ingreso.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"superadmin.email=dueno@goram-test.sv", "superadmin.password=ClaveLarga12345"})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantId;

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            if (tenantId != null) {
                jdbcTemplate.update("DELETE FROM auditoria WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM pagos WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM usuarios WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM suscripciones WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
            tenantId = null;
        } finally {
            TenantContext.clear();
        }
    }

    // el dueño se crea una sola vez al arrancar: se borra al final de todas las pruebas
    @AfterAll
    void borrarDueno() {
        TenantContext.set(null, true);
        try {
            jdbcTemplate.update("DELETE FROM usuarios WHERE email = 'dueno@goram-test.sv'");
        } finally {
            TenantContext.clear();
        }
    }

    private String token(String email, String clave) throws Exception {
        String json = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, clave)))
                .andReturn().getResponse().getContentAsString();
        JsonNode n = objectMapper.readTree(json);
        return n.has("token") ? n.get("token").asText() : null;
    }

    @Test
    void elDuenoActivaConPagoManualYPuedeSuspender() throws Exception {
        String registro = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreClinica":"Clinica Admin Test","nit":"06142000000777","nombreAdmin":"Dra. Test",
                         "emailAdmin":"admin@admin-test.sv","password":"password123","planCodigo":"CONSULTORIO"}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(objectMapper.readTree(registro).get("tenantId").asText());
        String clinica = token("admin@admin-test.sv", "password123");
        String dueno = token("dueno@goram-test.sv", "ClaveLarga12345");
        assertThat(dueno).isNotNull();

        // recien registrada: no pago, no trabaja
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + clinica)).andExpect(status().isPaymentRequired());
        JsonNode lista = objectMapper.readTree(mockMvc.perform(get("/api/v1/admin/clinicas").header("Authorization", "Bearer " + dueno))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode fila = null;
        for (JsonNode c : lista) if (c.get("id").asText().equals(tenantId.toString())) fila = c;
        assertThat(fila).isNotNull();
        assertThat(fila.get("requierePago").asBoolean()).isTrue();
        assertThat(fila.get("adminEmail").asText()).isEqualTo("admin@admin-test.sv");

        // pago por transferencia de 2 meses
        JsonNode activa = objectMapper.readTree(mockMvc.perform(post("/api/v1/admin/clinicas/" + tenantId + "/pago-manual")
                        .header("Authorization", "Bearer " + dueno).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"meses\":2,\"referencia\":\"Transferencia 0042\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(activa.get("requierePago").asBoolean()).isFalse();
        assertThat(activa.get("estadoSuscripcion").asText()).isEqualTo("ACTIVA");
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + clinica)).andExpect(status().isOk());

        // una clinica, aunque este al dia, no entra al panel de GoRam
        mockMvc.perform(get("/api/v1/admin/clinicas").header("Authorization", "Bearer " + clinica)).andExpect(status().isForbidden());

        // suspension manual: ya no puede ingresar
        mockMvc.perform(post("/api/v1/admin/clinicas/" + tenantId + "/estado").header("Authorization", "Bearer " + dueno)
                .contentType(MediaType.APPLICATION_JSON).content("{\"activa\":false}")).andExpect(status().isOk());
        assertThat(token("admin@admin-test.sv", "password123")).isNull();

        mockMvc.perform(get("/api/v1/admin/resumen").header("Authorization", "Bearer " + dueno)).andExpect(status().isOk());
    }

    // Los gastos de operar GoRam: los anuales se reparten en 12 y la ganancia
    // del mes es lo que entra menos lo que se gasta. Solo el dueño los ve.
    @Test
    void losGastosRestanDelIngresoYLosAnualesSeRepartenEnDoceMeses() throws Exception {
        String dueno = token("dueno@goram-test.sv", "ClaveLarga12345");
        JsonNode antes = resumen(dueno);

        JsonNode anual = objectMapper.readTree(mockMvc.perform(post("/api/v1/admin/gastos").header("Authorization", "Bearer " + dueno)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"concepto\":\"Prueba anual\",\"monto\":120,\"frecuencia\":\"ANUAL\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(anual.get("alMes").decimalValue()).isEqualByComparingTo("10.00");

        JsonNode despues = resumen(dueno);
        assertThat(despues.get("gastoMensual").decimalValue())
                .isEqualByComparingTo(antes.get("gastoMensual").decimalValue().add(new java.math.BigDecimal("10.00")));
        assertThat(despues.get("gananciaMensual").decimalValue())
                .isEqualByComparingTo(despues.get("ingresoMensual").decimalValue().subtract(despues.get("gastoMensual").decimalValue()));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/gastos/" + anual.get("id").asText())
                .header("Authorization", "Bearer " + dueno)).andExpect(status().isNoContent());
        assertThat(resumen(dueno).get("gastoMensual").decimalValue()).isEqualByComparingTo(antes.get("gastoMensual").decimalValue());

        // una clinica no puede ver los gastos de GoRam
        String registro = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreClinica":"Clinica Gastos Test","nit":"06142000000778","nombreAdmin":"Dra. Gastos",
                         "emailAdmin":"admin@gastos-test.sv","password":"password123","planCodigo":"CONSULTORIO"}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(objectMapper.readTree(registro).get("tenantId").asText());
        mockMvc.perform(get("/api/v1/admin/gastos").header("Authorization", "Bearer " + token("admin@gastos-test.sv", "password123")))
                .andExpect(status().is4xxClientError());
    }

    private JsonNode resumen(String dueno) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/api/v1/admin/resumen").header("Authorization", "Bearer " + dueno))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
}
