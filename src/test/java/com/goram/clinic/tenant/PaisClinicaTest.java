package com.goram.clinic.tenant;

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

// Expansion a Centroamerica (V32): una clinica registrada sin pais sigue
// siendo de El Salvador, como todas las anteriores; una de Guatemala o
// Honduras lleva su pais en la sesion y en los datos de la clinica, que es
// lo que usa la interfaz para cambiar etiquetas (DPI, colegiado, +502...).
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class PaisClinicaTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<UUID> tenants = new ArrayList<>();

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            for (UUID id : tenants) {
                jdbcTemplate.update("DELETE FROM usuarios WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM auditoria WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM pagos WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM suscripciones WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", id);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private String registrar(String paisJson) throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String email = "pais-" + sufijo + "@test.com";
        String body = """
                {"nombreClinica":"Clinica Pais","nit":"P-%s","giro":"Salud",
                 "nombreAdmin":"Admin","emailAdmin":"%s","password":"password123","planCodigo":"CLINICA"%s}
                """.formatted(sufijo, email, paisJson);
        String json = mockMvc.perform(post("/api/v1/clinicas/registro")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        tenants.add(UUID.fromString(objectMapper.readTree(json).get("tenantId").asText()));
        return email;
    }

    private JsonNode login(String email) throws Exception {
        String json = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json);
    }

    private String paisDeLaClinica(String token) throws Exception {
        String json = mockMvc.perform(get("/api/v1/clinica").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("pais").asText();
    }

    @Test
    void sinPaisQuedaComoElSalvador() throws Exception {
        JsonNode sesion = login(registrar(""));
        assertThat(sesion.get("pais").asText()).isEqualTo("SV");
        assertThat(paisDeLaClinica(sesion.get("token").asText())).isEqualTo("SV");
    }

    @Test
    void guatemalaYHondurasLlevanSuPais() throws Exception {
        JsonNode gt = login(registrar(",\"pais\":\"GT\""));
        assertThat(gt.get("pais").asText()).isEqualTo("GT");
        assertThat(paisDeLaClinica(gt.get("token").asText())).isEqualTo("GT");

        JsonNode hn = login(registrar(",\"pais\":\"HN\""));
        assertThat(hn.get("pais").asText()).isEqualTo("HN");
    }

    @Test
    void paisNoDisponibleSeRechaza() throws Exception {
        mockMvc.perform(post("/api/v1/clinicas/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreClinica":"Clinica US","nit":"US-1","nombreAdmin":"Admin",
                                 "emailAdmin":"us@test.com","password":"password123","planCodigo":"CLINICA","pais":"US"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void enElSalvadorDosClinicasSeRegistranSinNit() throws Exception {
        for (int n = 0; n < 2; n++) {
            String sufijo = UUID.randomUUID().toString().substring(0, 8);
            String json = mockMvc.perform(post("/api/v1/clinicas/registro")
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"nombreClinica":"Sin NIT","nit":null,"nombreAdmin":"Dra. Sin NIT",
                                     "emailAdmin":"sin-nit-%s@test.com","password":"password123","planCodigo":"CONSULTORIO"}
                                    """.formatted(sufijo)))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            tenants.add(UUID.fromString(objectMapper.readTree(json).get("tenantId").asText()));
        }
    }
}
