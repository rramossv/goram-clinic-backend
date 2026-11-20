package com.goram.clinic.referido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// Programa de referidos de punta a punta: la clinica invitada se registra con
// el enlace, al pagar su primer mes la que invito recibe su premio una sola
// vez, y ese saldo se descuenta del siguiente cobro de quien invito.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"pagos.simulados=true", "superadmin.email=dueno@referidos-test.sv", "superadmin.password=ClaveLarga12345"})
@AutoConfigureMockMvc
class ReferidosTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    // en orden de creacion; se borran al reves por la referencia referido_por
    private final List<UUID> tenants = new ArrayList<>();

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            // el premio de una clinica apunta al pago de otra: primero la billetera de todas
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
            jdbcTemplate.update("DELETE FROM usuarios WHERE email = 'dueno@referidos-test.sv'");
        } finally {
            TenantContext.clear();
        }
    }

    private String registrar(String nombre, String nit, String email, String codigo) throws Exception {
        String cuerpo = """
                {"nombreClinica":"%s","nit":"%s","nombreAdmin":"Dra. Test","emailAdmin":"%s",
                 "password":"password123","planCodigo":"CONSULTORIO","codigoReferido":%s}"""
                .formatted(nombre, nit, email, codigo == null ? "null" : "\"" + codigo + "\"");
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

    private JsonNode getJson(String url, String token) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode pagar(String token) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/v1/suscripciones/pagar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void laInvitadaPagaYQuienInvitoPagaMenosElSiguienteMes() throws Exception {
        String ana = registrar("Consultorio Ana Ref", "06142000000881", "ana@referidos-test.sv", null);
        pagar(ana);
        String codigo = getJson("/api/v1/suscripciones/billetera", ana).get("codigo").asText();
        assertThat(codigo).hasSize(6);

        // el formulario publico muestra quien invita
        JsonNode invitacion = objectMapper.readTree(mockMvc.perform(get("/api/v1/publico/invitacion/" + codigo.toLowerCase()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(invitacion.get("clinica").asText()).isEqualTo("Consultorio Ana Ref");
        mockMvc.perform(get("/api/v1/publico/invitacion/ZZZZZZ")).andExpect(status().isNotFound());

        // GoRam le da $5 a esta clinica en particular
        String dueno = token("dueno@referidos-test.sv", "ClaveLarga12345");
        mockMvc.perform(post("/api/v1/admin/clinicas/" + tenants.get(0) + "/premio-referido").header("Authorization", "Bearer " + dueno)
                .contentType(MediaType.APPLICATION_JSON).content("{\"monto\":5}")).andExpect(status().isOk());

        // dos invitadas: registrarse no basta, el premio llega cuando pagan
        String beto = registrar("Clinica Beto Ref", "06142000000882", "beto@referidos-test.sv", codigo);
        String caro = registrar("Clinica Caro Ref", "06142000000883", "caro@referidos-test.sv", codigo);
        JsonNode antes = getJson("/api/v1/suscripciones/billetera", ana);
        assertThat(antes.get("saldo").decimalValue()).isEqualByComparingTo("0");
        assertThat(antes.get("invitadas")).hasSize(2);

        pagar(beto);
        pagar(caro);
        pagar(beto); // el segundo pago de la misma invitada no vuelve a premiar

        JsonNode despues = getJson("/api/v1/suscripciones/billetera", ana);
        assertThat(despues.get("saldo").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(despues.get("proximoCobroTarjeta").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(despues.get("invitadas").get(0).get("monto").decimalValue()).isEqualByComparingTo("5.00");

        // plan de $30 con $10 en la billetera: a la tarjeta van $20
        JsonNode cobro = pagar(ana);
        assertThat(cobro.get("monto").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(cobro.get("cubiertoBilletera").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(getJson("/api/v1/suscripciones/billetera", ana).get("saldo").decimalValue()).isEqualByComparingTo("0");

        // la invitada no ve la billetera de quien la invito
        assertThat(getJson("/api/v1/suscripciones/billetera", beto).get("invitadas")).isEmpty();
        assertThat(getJson("/api/v1/suscripciones/billetera", beto).get("saldo").decimalValue()).isEqualByComparingTo("0");
    }
}
