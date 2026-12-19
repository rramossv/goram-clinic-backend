package com.goram.clinic.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.tenancy.TenantContext;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// Prueba gratis de 7 dias sin tarjeta (campana /prueba): entra sin pagar,
// vence al terminar el dia 7, recibe correos los dias 5 y 6, y quien llega
// por el flujo normal sigue teniendo que pagar antes de entrar.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class PruebaGratisTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private AccesoSuscripcion acceso;
    @Autowired
    private PruebaGratis pruebaGratis;
    @MockitoBean
    private EmailSender emailSender;

    private final List<UUID> tenants = new ArrayList<>();

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            for (UUID id : tenants) {
                jdbcTemplate.update("DELETE FROM citas WHERE tenant_id = ?", id);
                jdbcTemplate.update("DELETE FROM pacientes WHERE tenant_id = ?", id);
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

    private record Cuenta(UUID tenantId, String token, String email) {
    }

    private Cuenta registrar(String extra) throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String email = "prueba-" + sufijo + "@test.com";
        String body = """
                {"nombreClinica":"Consultorio Prueba","nit":"PG-%s","nombreAdmin":"Dra. Ana Martinez",
                 "emailAdmin":"%s","password":"password123","planCodigo":"CONSULTORIO","tipoPractica":"INDIVIDUAL"%s}
                """.formatted(sufijo, email, extra);
        String json = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID tenantId = UUID.fromString(objectMapper.readTree(json).get("tenantId").asText());
        tenants.add(tenantId);
        String login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Cuenta(tenantId, objectMapper.readTree(login).get("token").asText(), email);
    }

    private JsonNode leer(String ruta, Cuenta c) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get(ruta).header("Authorization", "Bearer " + c.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    /** Corre la prueba hacia atras: hoy queda como el dia indicado (1 a 8). */
    private void ponerEnDia(Cuenta c, int dia) {
        Instant hasta = PruebaGratis.finDePrueba("America/El_Salvador", Instant.now().minus(dia - 1, ChronoUnit.DAYS));
        TenantContext.set(null, true);
        try {
            jdbcTemplate.update("UPDATE suscripciones SET prueba_hasta = ?, proxima_fecha_cobro = ? WHERE tenant_id = ?",
                    Timestamp.from(hasta), Timestamp.from(hasta), c.tenantId());
        } finally {
            TenantContext.clear();
        }
        acceso.olvidar(c.tenantId());
    }

    @Test
    void sinPruebaSigueExigiendoElPagoAntesDeEntrar() throws Exception {
        Cuenta c = registrar("");
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + c.token()))
                .andExpect(status().isPaymentRequired());
        JsonNode s = leer("/api/v1/suscripciones/actual", c);
        assertThat(s.get("pruebaHasta").isNull()).isTrue();
        assertThat(s.get("requierePago").asBoolean()).isTrue();
    }

    @Test
    void laPruebaExigeTelefono() throws Exception {
        mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreClinica":"Sin Tel","nit":"PG-SINTEL","nombreAdmin":"Dr. Paz","emailAdmin":"sintel@test.com",
                         "password":"password123","planCodigo":"CONSULTORIO","tipoPractica":"INDIVIDUAL","prueba":true}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void conPruebaEntraSinPagarYVenceAlTerminarElDia7() throws Exception {
        Cuenta c = registrar(",\"prueba\":true,\"telefono\":\"7000-0000\"");
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + c.token())).andExpect(status().isOk());

        JsonNode s = leer("/api/v1/suscripciones/actual", c);
        assertThat(s.get("requierePago").asBoolean()).isFalse();
        assertThat(s.get("pruebaHasta").isNull()).isFalse();
        // la prueba no es "gracia por pago fallido": no debe salir ese aviso
        assertThat(s.get("finGracia").isNull()).isTrue();

        JsonNode p = leer("/api/v1/suscripciones/prueba", c);
        assertThat(p.get("dia").asInt()).isEqualTo(1);
        assertThat(p.get("diasRestantes").asInt()).isEqualTo(7);
        assertThat(p.get("vencida").asBoolean()).isFalse();
        assertThat(p.get("nombreAdmin").asText()).isEqualTo("Dra. Ana Martinez");

        ponerEnDia(c, 7);
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + c.token())).andExpect(status().isOk());
        assertThat(leer("/api/v1/suscripciones/prueba", c).get("diasRestantes").asInt()).isEqualTo(1);

        ponerEnDia(c, 8);
        mockMvc.perform(get("/api/v1/pacientes").header("Authorization", "Bearer " + c.token()))
                .andExpect(status().isPaymentRequired());
        // bloqueada sigue pudiendo ver su resumen y pagar
        JsonNode vencida = leer("/api/v1/suscripciones/prueba", c);
        assertThat(vencida.get("vencida").asBoolean()).isTrue();
        JsonNode s2 = leer("/api/v1/suscripciones/actual", c);
        assertThat(s2.get("requierePago").asBoolean()).isTrue();
        assertThat(s2.get("pruebaHasta").isNull()).isFalse();
    }

    @Test
    void correoLosDias5y6UnaSolaVez() throws Exception {
        Cuenta c = registrar(",\"prueba\":true,\"telefono\":\"7000-0000\"");
        String correo = c.email();
        clearInvocations(emailSender);

        ponerEnDia(c, 4);
        avisar();
        verify(emailSender, never()).enviar(eq(correo), anyString(), anyString());

        ponerEnDia(c, 5);
        avisar();
        avisar();
        verify(emailSender, times(1)).enviar(eq(correo), contains("3 días"), contains("/activar"));

        ponerEnDia(c, 6);
        avisar();
        verify(emailSender, times(1)).enviar(eq(correo), contains("2 días"), anyString());
    }

    @Test
    void guardaLaAtribucionDelAnuncio() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String json = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "200.1.2.3, 10.0.0.1")
                        .header("User-Agent", "Mozilla/5.0 prueba")
                        .content("""
                                {"nombreClinica":"Atribucion","nit":"PG-A%s","nombreAdmin":"Dr. Paz","emailAdmin":"atr-%s@test.com",
                                 "password":"password123","planCodigo":"CONSULTORIO","tipoPractica":"INDIVIDUAL","prueba":true,
                                 "telefono":"7000-0000","metaEventId":"ev-123","fbp":"fb.1.1.111","fbc":"fb.1.1.abc",
                                 "origen":"utm_source=facebook&utm_campaign=prueba7"}
                                """.formatted(sufijo, sufijo)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID tenantId = UUID.fromString(objectMapper.readTree(json).get("tenantId").asText());
        tenants.add(tenantId);
        TenantContext.set(null, true);
        try {
            var fila = jdbcTemplate.queryForMap(
                    "SELECT meta_fbp, meta_fbc, meta_ip, meta_user_agent, origen_campana, telefono FROM tenants WHERE id = ?", tenantId);
            assertThat(fila.get("meta_fbp")).isEqualTo("fb.1.1.111");
            assertThat(fila.get("meta_fbc")).isEqualTo("fb.1.1.abc");
            assertThat(fila.get("meta_ip")).isEqualTo("200.1.2.3");
            assertThat(fila.get("meta_user_agent")).isEqualTo("Mozilla/5.0 prueba");
            assertThat(fila.get("origen_campana")).isEqualTo("utm_source=facebook&utm_campaign=prueba7");
            assertThat(fila.get("telefono")).isEqualTo("7000-0000");
        } finally {
            TenantContext.clear();
        }
    }

    private void avisar() {
        TenantContext.set(null, true);
        try {
            pruebaGratis.avisar();
        } finally {
            TenantContext.clear();
        }
    }
}
