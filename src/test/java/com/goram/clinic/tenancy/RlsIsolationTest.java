package com.goram.clinic.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// El aislamiento entre clinicas es la garantia de seguridad mas importante
// de todo el sistema (CLAUDE.md seccion 3: "no solo un WHERE tenant_id en el
// codigo -- eso se puede olvidar en un query"). Este test pega contra el
// stack HTTP real (filtros + JWT + RLS de Postgres), no contra repositorios
// mockeados, porque es la unica forma de detectar un WHERE faltante o una
// politica RLS mal escrita.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class RlsIsolationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantIdA;
    private UUID tenantIdB;

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            for (UUID tenantId : new UUID[] {tenantIdA, tenantIdB}) {
                if (tenantId == null) continue;
                jdbcTemplate.update("DELETE FROM pacientes WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM usuarios WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM auditoria WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM pagos WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM suscripciones WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private record Clinica(UUID tenantId, String token) {
    }

    private Clinica registrarYLoguear(String nit, String email) throws Exception {
        String registroBody = """
                {"nombreClinica":"Clinica %s","nit":"%s","nrc":"111111","giro":"Salud",
                 "nombreAdmin":"Admin","emailAdmin":"%s","password":"password123","planCodigo":"CLINICA"}
                """.formatted(nit, nit, email);

        String registroJson = mockMvc.perform(post("/api/v1/clinicas/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registroBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID tenantId = UUID.fromString(objectMapper.readTree(registroJson).get("tenantId").asText());

        String loginBody = """
                {"email":"%s","password":"password123"}
                """.formatted(email);
        String loginJson = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(loginJson).get("token").asText();
        // sin dias de prueba: la clinica paga antes de poder trabajar
        mockMvc.perform(post("/api/v1/suscripciones/pagar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        return new Clinica(tenantId, token);
    }

    private String crearPaciente(String token, String nombre) throws Exception {
        String body = """
                {"nombre":"%s"}
                """.formatted(nombre);
        String json = mockMvc.perform(post("/api/v1/pacientes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("id").asText();
    }

    @Test
    void unaClinicaNoVeLosPacientesDeOtra() throws Exception {
        Clinica a = registrarYLoguear("06141000000001", "adminA@rls-test.com");
        tenantIdA = a.tenantId();
        Clinica b = registrarYLoguear("06141000000002", "adminB@rls-test.com");
        tenantIdB = b.tenantId();

        crearPaciente(a.token(), "Paciente De A");
        crearPaciente(b.token(), "Paciente De B");

        String listaA = mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode nodosA = objectMapper.readTree(listaA);
        assertThat(nodosA).hasSize(1);
        assertThat(nodosA.get(0).get("nombre").asText()).isEqualTo("Paciente De A");

        String listaB = mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + b.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode nodosB = objectMapper.readTree(listaB);
        assertThat(nodosB).hasSize(1);
        assertThat(nodosB.get(0).get("nombre").asText()).isEqualTo("Paciente De B");
    }

    @Test
    void noSePuedeLeerPorIdUnPacienteDeOtraClinica() throws Exception {
        Clinica a = registrarYLoguear("06141000000003", "adminC@rls-test.com");
        tenantIdA = a.tenantId();
        Clinica b = registrarYLoguear("06141000000004", "adminD@rls-test.com");
        tenantIdB = b.tenantId();

        String idPacienteDeA = crearPaciente(a.token(), "Paciente Confidencial");

        // RLS filtra la fila a nivel de base de datos: para el tenant B, ese
        // id simplemente no existe -> 404, nunca 200 con datos ajenos.
        mockMvc.perform(get("/api/v1/pacientes/" + idPacienteDeA).header("Authorization", "Bearer " + b.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/pacientes/" + idPacienteDeA).header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isOk());
    }

    @Test
    void unaClinicaNoVeElPersonalDeOtra() throws Exception {
        Clinica a = registrarYLoguear("06141000000005", "adminE@rls-test.com");
        tenantIdA = a.tenantId();
        Clinica b = registrarYLoguear("06141000000006", "adminF@rls-test.com");
        tenantIdB = b.tenantId();

        String usuariosA = mockMvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + a.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode nodosA = objectMapper.readTree(usuariosA);

        assertThat(nodosA).hasSize(1);
        assertThat(nodosA.get(0).get("email").asText()).isEqualTo("adminE@rls-test.com");
    }
}
