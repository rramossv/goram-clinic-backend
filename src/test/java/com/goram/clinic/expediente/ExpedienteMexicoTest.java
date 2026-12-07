package com.goram.clinic.expediente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.web.servlet.ResultMatcher;

// Mexico (NOM-004): zona horaria del estado, CURP valida, historia clinica,
// nota firmada que ya no se altera (se corrige con nota aclaratoria) y
// consentimiento informado con dos testigos.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class ExpedienteMexicoTest {

    private static final String FIRMA = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantId;
    private String token;
    private UUID usuarioId;

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            if (tenantId != null) {
                for (String tabla : new String[] {"notas_aclaratorias", "consentimientos", "historias_clinicas", "consultas", "citas",
                        "pacientes", "auditoria", "usuarios", "pagos", "suscripciones"}) {
                    jdbcTemplate.update("DELETE FROM " + tabla + " WHERE tenant_id = ?", tenantId);
                }
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private JsonNode llamar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String body, ResultMatcher esperado) throws Exception {
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String json = mockMvc.perform(req).andExpect(esperado).andReturn().getResponse().getContentAsString();
        return json.isBlank() ? null : objectMapper.readTree(json);
    }

    private void registrarMexico() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String email = "mx-" + sufijo + "@test.com";
        JsonNode r = llamar(post("/api/v1/clinicas/registro"), """
                {"nombreClinica":"Consultorio Tijuana","nit":"MX-%s","nombreAdmin":"Dra. Ana Torres","emailAdmin":"%s",
                 "password":"password123","planCodigo":"CONSULTORIO","tipoPractica":"INDIVIDUAL","pais":"MX","zonaHoraria":"America/Tijuana"}
                """.formatted(sufijo, email), status().isCreated());
        tenantId = UUID.fromString(r.get("tenantId").asText());
        TenantContext.set(null, true);
        try {
            jdbcTemplate.update("UPDATE suscripciones SET estado = 'ACTIVA', proxima_fecha_cobro = now() + interval '30 days' WHERE tenant_id = ?", tenantId);
        } finally {
            TenantContext.clear();
        }
        JsonNode sesion = llamar(post("/api/v1/auth/login"), "{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email), status().isOk());
        assertThat(sesion.get("pais").asText()).isEqualTo("MX");
        assertThat(sesion.get("zonaHoraria").asText()).isEqualTo("America/Tijuana");
        token = sesion.get("token").asText();
        usuarioId = UUID.fromString(sesion.get("usuarioId").asText());
    }

    @Test
    void expedienteCompletoNom004() throws Exception {
        registrarMexico();

        // CURP: mal escrita se rechaza; bien escrita se guarda en mayusculas
        llamar(post("/api/v1/pacientes"), "{\"nombre\":\"María López\",\"documentoIdentidad\":\"12345\"}", status().isBadRequest());
        JsonNode paciente = llamar(post("/api/v1/pacientes"),
                "{\"nombre\":\"María López\",\"documentoIdentidad\":\"lopm900101mdfprr09\",\"tutorNombre\":\"Rosa Martínez\"}", status().isCreated());
        assertThat(paciente.get("documentoIdentidad").asText()).isEqualTo("LOPM900101MDFPRR09");
        assertThat(paciente.get("tutorNombre").asText()).isEqualTo("Rosa Martínez");
        String pacienteId = paciente.get("id").asText();

        // historia clinica: vacia (204), se guarda y se lee
        llamar(get("/api/v1/pacientes/" + pacienteId + "/historia-clinica"), null, status().isNoContent());
        llamar(put("/api/v1/pacientes/" + pacienteId + "/historia-clinica"),
                "{\"heredofamiliares\":\"Madre con diabetes tipo 2\",\"pronostico\":\"Bueno\"}", status().isOk());
        JsonNode historia = llamar(get("/api/v1/pacientes/" + pacienteId + "/historia-clinica"), null, status().isOk());
        assertThat(historia.get("heredofamiliares").asText()).isEqualTo("Madre con diabetes tipo 2");
        assertThat(historia.get("actualizadaPorNombre").asText()).isEqualTo("Dra. Ana Torres");

        // nota de evolucion: sin pronostico no se firma
        Instant manana = Instant.now().plus(1, ChronoUnit.DAYS);
        JsonNode cita = llamar(post("/api/v1/citas"), """
                {"pacienteId":"%s","doctorId":"%s","fechaHora":"%s","duracionMinutos":30,"fueraDeHorario":true}
                """.formatted(pacienteId, usuarioId, manana), status().isCreated());
        String citaId = cita.get("id").asText();
        JsonNode consulta = llamar(post("/api/v1/consultas"),
                "{\"citaId\":\"%s\",\"diagnostico\":\"Faringitis aguda\"}".formatted(citaId), status().isCreated());
        String consultaId = consulta.get("id").asText();
        llamar(post("/api/v1/consultas/" + consultaId + "/firmar"), null, status().isBadRequest());

        // con pronostico se firma; firmada ya no se modifica
        llamar(put("/api/v1/consultas/" + consultaId),
                "{\"citaId\":\"%s\",\"diagnostico\":\"Faringitis aguda\",\"pronostico\":\"Favorable\"}".formatted(citaId), status().isOk());
        JsonNode firmada = llamar(post("/api/v1/consultas/" + consultaId + "/firmar"), null, status().isOk());
        assertThat(firmada.get("firmadaEn").isNull()).isFalse();
        llamar(put("/api/v1/consultas/" + consultaId),
                "{\"citaId\":\"%s\",\"diagnostico\":\"Otra cosa\",\"pronostico\":\"Favorable\"}".formatted(citaId), status().isConflict());

        // la correccion va como nota aclaratoria, con autor; la original queda igual
        JsonNode aclarada = llamar(post("/api/v1/consultas/" + consultaId + "/aclaraciones"),
                "{\"texto\":\"La temperatura correcta es 37.8\"}", status().isOk());
        assertThat(aclarada.get("diagnostico").asText()).isEqualTo("Faringitis aguda");
        assertThat(aclarada.get("aclaraciones").get(0).get("autorNombre").asText()).isEqualTo("Dra. Ana Torres");
        assertThat(llamar(get("/api/v1/consultas/" + consultaId), null, status().isOk()).get("aclaraciones").size()).isEqualTo(1);

        // consentimiento: en Mexico sin dos testigos no se acepta
        String sinTestigos = """
                {"titulo":"Consentimiento para curación","contenido":"Autorizo...","firmanteNombre":"Rosa Martínez",
                 "firmanteParentesco":"Madre","firmaFirmante":"%s"}
                """.formatted(FIRMA);
        llamar(post("/api/v1/pacientes/" + pacienteId + "/consentimientos"), sinTestigos, status().isBadRequest());
        String conTestigos = sinTestigos.replace("\"firmaFirmante\"",
                "\"testigo1Nombre\":\"Luis Ruiz\",\"testigo1Firma\":\"%s\",\"testigo2Nombre\":\"Eva Soto\",\"testigo2Firma\":\"%s\",\"firmaFirmante\"".formatted(FIRMA, FIRMA));
        JsonNode consentimiento = llamar(post("/api/v1/pacientes/" + pacienteId + "/consentimientos"), conTestigos, status().isCreated());
        assertThat(consentimiento.get("medicoNombre").asText()).isEqualTo("Dra. Ana Torres");
        assertThat(llamar(get("/api/v1/pacientes/" + pacienteId + "/consentimientos"), null, status().isOk()).size()).isEqualTo(1);
    }

    @Test
    void zonaQueNoEsDelPaisSeIgnora() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        JsonNode r = llamar(post("/api/v1/clinicas/registro"), """
                {"nombreClinica":"Clinica Panama","nit":"PA-%s","nombreAdmin":"Admin","emailAdmin":"pa-%s@test.com",
                 "password":"password123","planCodigo":"CLINICA","pais":"PA","zonaHoraria":"America/Tijuana"}
                """.formatted(sufijo, sufijo), status().isCreated());
        tenantId = UUID.fromString(r.get("tenantId").asText());
        TenantContext.set(null, true);
        try {
            assertThat(jdbcTemplate.queryForObject("SELECT zona_horaria FROM tenants WHERE id = ?", String.class, tenantId))
                    .isEqualTo("America/Panama");
        } finally {
            TenantContext.clear();
        }
    }
}
