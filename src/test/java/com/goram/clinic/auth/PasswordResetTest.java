package com.goram.clinic.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// "Olvide mi contrasena" es el unico camino de recuperacion para un
// ADMIN_CLINICA sin nadie por encima que le pueda resetear la clave (ver
// UsuarioService.restablecerPassword). Si el token no expira o se puede
// reusar, cualquiera con acceso momentaneo al correo de alguien se queda
// con su cuenta para siempre.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class PasswordResetTest {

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
                jdbcTemplate.update("DELETE FROM usuarios WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM suscripciones WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private String registrarClinica(String nit, String email) throws Exception {
        String body = """
                {"nombreClinica":"Clinica Reset","nit":"%s","nrc":"111111","giro":"Salud",
                 "nombreAdmin":"Admin","emailAdmin":"%s","password":"password123","planCodigo":"CLINICA"}
                """.formatted(nit, email);

        String json = mockMvc.perform(post("/api/v1/clinicas/registro")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(objectMapper.readTree(json).get("tenantId").asText());
        return email;
    }

    private void solicitarReset(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/olvide-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(email)))
                .andExpect(status().isNoContent());
    }

    private String tokenDe(String email) {
        TenantContext.set(null, true);
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT password_reset_token FROM usuarios WHERE email = ?", String.class, email);
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void solicitarConEmailExistenteGeneraUnToken() throws Exception {
        String email = registrarClinica("06147000000001", "admin1@reset-test.com");

        solicitarReset(email);

        assertThat(tokenDe(email)).isNotBlank();
    }

    @Test
    void solicitarConEmailInexistenteNoRevelaNadaYResponde204() throws Exception {
        mockMvc.perform(post("/api/v1/auth/olvide-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"no-existe@reset-test.com\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void tokenValidoPermiteElegirClaveNuevaYLoguearseConElla() throws Exception {
        String email = registrarClinica("06147000000002", "admin2@reset-test.com");
        solicitarReset(email);
        String token = tokenDe(email);

        mockMvc.perform(post("/api/v1/auth/restablecer-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"passwordNueva\":\"claveNuevaTest123\"}".formatted(token)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"claveNuevaTest123\"}".formatted(email)))
                .andExpect(status().isOk());

        // la clave vieja ya no sirve
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenYaUsadoNoSePuedeReutilizar() throws Exception {
        String email = registrarClinica("06147000000003", "admin3@reset-test.com");
        solicitarReset(email);
        String token = tokenDe(email);

        mockMvc.perform(post("/api/v1/auth/restablecer-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"passwordNueva\":\"primeraClaveNueva1\"}".formatted(token)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/restablecer-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"passwordNueva\":\"segundaClaveNueva2\"}".formatted(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unTokenExpiradoEsRechazado() throws Exception {
        String email = registrarClinica("06147000000004", "admin4@reset-test.com");
        solicitarReset(email);
        String token = tokenDe(email);

        TenantContext.set(null, true);
        try {
            jdbcTemplate.update("UPDATE usuarios SET password_reset_expira_en = ? WHERE email = ?",
                    java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)), email);
        } finally {
            TenantContext.clear();
        }

        mockMvc.perform(post("/api/v1/auth/restablecer-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"passwordNueva\":\"claveQueNoDeberiaAplicar1\"}".formatted(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unTokenInventadoEsRechazado() throws Exception {
        mockMvc.perform(post("/api/v1/auth/restablecer-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"token-que-no-existe\",\"passwordNueva\":\"claveCualquiera1\"}"))
                .andExpect(status().isBadRequest());
    }
}
