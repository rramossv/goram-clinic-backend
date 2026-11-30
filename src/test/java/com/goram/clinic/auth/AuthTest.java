package com.goram.clinic.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// El login es el unico endpoint que corre "a ciegas" de tenant (busca por
// email antes de saber a que clinica pertenece), y es el punto donde se
// aplica el gate de "usuario desactivado" y "clinica suspendida por falta
// de pago" (ver AuthService). Si esto se rompe, cualquiera de los dos
// controles de acceso deja de funcionar en silencio.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class AuthTest {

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
                jdbcTemplate.update("DELETE FROM auditoria WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM pagos WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM suscripciones WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private String registrarClinica(String nit, String email) throws Exception {
        String body = """
                {"nombreClinica":"Clinica Auth","nit":"%s","nrc":"111111","giro":"Salud",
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

    private String login(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getContentAsString();
    }

    // Con 403 el frontend no sabia que la sesion habia vencido y seguia
    // "logueado" con todo fallando; el 401 es lo que dispara volver a login.
    @Test
    void sinTokenOTokenInvalidoResponde401() throws Exception {
        mockMvc.perform(get("/api/v1/pacientes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer token-vencido"))
                .andExpect(status().isUnauthorized());
    }

    // Sin dias de prueba: registrada pero sin pagar, solo puede ver su
    // suscripcion y pagar; al pagar se habilita todo de inmediato.
    @Test
    void sinPagarElSistemaRespondeQueFaltaElPago() throws Exception {
        String email = registrarClinica("06142000000009", "admin9@auth-test.com");
        String token = objectMapper.readTree(login(email, "password123")).get("token").asText();

        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + token))
                .andExpect(status().isPaymentRequired());
        mockMvc.perform(get("/api/v1/suscripciones/actual").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/suscripciones/pagar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void rechazaCredencialesIncorrectas() throws Exception {
        String email = registrarClinica("06142000000001", "admin1@auth-test.com");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"claveIncorrecta"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aceptaCredencialesCorrectasYDevuelveElTenantCorrecto() throws Exception {
        String email = registrarClinica("06142000000002", "admin2@auth-test.com");

        String json = login(email, "password123");
        var nodo = objectMapper.readTree(json);

        assertThat(nodo.get("token").asText()).isNotBlank();
        assertThat(nodo.get("tenantId").asText()).isEqualTo(tenantId.toString());
        assertThat(nodo.get("rol").asText()).isEqualTo("ADMIN_CLINICA");
    }

    @Test
    void unUsuarioDesactivadoYaNoPuedeIniciarSesion() throws Exception {
        String emailAdmin = registrarClinica("06142000000003", "admin3@auth-test.com");
        String tokenAdmin = objectMapper.readTree(login(emailAdmin, "password123")).get("token").asText();
        mockMvc.perform(post("/api/v1/suscripciones/pagar").header("Authorization", "Bearer " + tokenAdmin)).andExpect(status().isOk());

        String crearDoctorJson = mockMvc.perform(post("/api/v1/usuarios")
                        .header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"Doctor Test","email":"doctor3@auth-test.com","password":"password123","rol":"DOCTOR"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String doctorId = objectMapper.readTree(crearDoctorJson).get("id").asText();

        // Confirma que SI podia loguearse antes de desactivarlo.
        String tokenDoctor = objectMapper.readTree(login("doctor3@auth-test.com", "password123")).get("token").asText();
        assertThat(tokenDoctor).isNotBlank();

        mockMvc.perform(patch("/api/v1/usuarios/" + doctorId + "/activo")
                        .header("Authorization", "Bearer " + tokenAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"doctor3@auth-test.com","password":"password123"}
                                """))
                .andExpect(status().isUnauthorized());

        // su sesion abierta tampoco se puede seguir renovando
        mockMvc.perform(post("/api/v1/auth/renovar").header("Authorization", "Bearer " + tokenDoctor))
                .andExpect(status().isUnauthorized());
    }

    // El medico deja el sistema abierto durante la consulta: el navegador
    // renueva la sesion y el token nuevo sirve igual que el del login.
    @Test
    void unaSesionAbiertaSeRenuevaConUnTokenNuevo() throws Exception {
        String email = registrarClinica("06142000000004", "admin4@auth-test.com");
        String token = objectMapper.readTree(login(email, "password123")).get("token").asText();
        mockMvc.perform(post("/api/v1/suscripciones/pagar").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        String json = mockMvc.perform(post("/api/v1/auth/renovar").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var nodo = objectMapper.readTree(json);
        assertThat(nodo.get("tenantId").asText()).isEqualTo(tenantId.toString());
        assertThat(nodo.get("expiraEnMinutos").asLong()).isGreaterThan(60);

        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + nodo.get("token").asText()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/renovar")).andExpect(status().isUnauthorized());
    }
}
