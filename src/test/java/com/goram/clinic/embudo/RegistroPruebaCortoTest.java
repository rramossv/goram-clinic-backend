package com.goram.clinic.embudo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Pais;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

// Registro de la prueba con solo 4 datos (nombre, correo, WhatsApp y
// contrasena), errores por campo, embudo del registro y aviso al dueno.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "avisos.registros=dueno@test.com")
@AutoConfigureMockMvc
class RegistroPruebaCortoTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EmbudoRegistroService embudo;
    @MockitoBean
    private EmailSender emailSender;

    private final List<UUID> tenants = new ArrayList<>();
    private final String intento = "test-" + UUID.randomUUID();

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            jdbc.update("DELETE FROM registro_eventos WHERE intento = ?", intento);
            for (UUID id : tenants) {
                jdbc.update("DELETE FROM registro_eventos WHERE tenant_id = ?", id);
                jdbc.update("DELETE FROM usuarios WHERE tenant_id = ?", id);
                jdbc.update("DELETE FROM auditoria WHERE tenant_id = ?", id);
                jdbc.update("DELETE FROM suscripciones WHERE tenant_id = ?", id);
                jdbc.update("DELETE FROM tenants WHERE id = ?", id);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private String cuerpo(String email, String telefono, String password) {
        return """
                {"nombreAdmin":"Dra. Ana Lopez","emailAdmin":"%s","telefono":"%s","password":"%s",
                 "planCodigo":"CONSULTORIO","prueba":true,"intento":"%s","origen":"utm_source=meta&utm_campaign=prueba7"}
                """.formatted(email, telefono, password, intento);
    }

    private List<Map<String, Object>> eventos() {
        TenantContext.set(null, true);
        try {
            return jdbc.queryForList("SELECT paso, tipo_error, campo, origen, tenant_id FROM registro_eventos WHERE intento = ?", intento);
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void conCuatroDatosCreaElConsultorioYEntraConElCorreoEnMayusculas() throws Exception {
        String email = "Ana." + UUID.randomUUID().toString().substring(0, 8) + "@Test.com";
        String json = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) Instagram 360.0")
                        .content(cuerpo(email, "+503 7000 1234", "clave1234")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID tenantId = UUID.fromString(objectMapper.readTree(json).get("tenantId").asText());
        tenants.add(tenantId);
        assertThat(objectMapper.readTree(json).get("nombreClinica").asText()).isEqualTo("Consultorio Dra. Ana Lopez");
        assertThat(objectMapper.readTree(json).get("emailAdmin").asText()).isEqualTo(email);

        TenantContext.set(null, true);
        try {
            Map<String, Object> t = jdbc.queryForMap("SELECT telefono, tipo_practica FROM tenants WHERE id = ?", tenantId);
            assertThat(t.get("telefono")).isEqualTo("7000-1234");
            assertThat(t.get("tipo_practica")).isEqualTo("INDIVIDUAL");
        } finally {
            TenantContext.clear();
        }

        // el celular escribio "Ana." con mayuscula: igual entra
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"clave1234\"}".formatted(email)))
                .andExpect(status().isOk());

        assertThat(eventos()).anySatisfy(e -> {
            assertThat(e.get("paso")).isEqualTo("COMPLETO");
            assertThat(e.get("tenant_id")).isEqualTo(tenantId);
            assertThat(e.get("origen")).isEqualTo("utm_source=meta&utm_campaign=prueba7");
        });
        verify(emailSender, timeout(3000)).enviar(eq("dueno@test.com"), contains("Dra. Ana Lopez"), contains("wa.me/50370001234"));
    }

    @Test
    void whatsappInvalidoDiceElCampoYQuedaAnotado() throws Exception {
        mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("tel." + UUID.randomUUID().toString().substring(0, 8) + "@test.com", "1234", "clave1234")))
                .andExpect(status().isBadRequest())
                .andExpect(r -> assertThat(r.getResponse().getContentAsString()).contains("WhatsApp: escriba los 8"));
        assertThat(eventos()).singleElement().satisfies(e -> {
            assertThat(e.get("paso")).isEqualTo("ERROR");
            assertThat(e.get("tipo_error")).isEqualTo("TELEFONO_INVALIDO");
            assertThat(e.get("campo")).isEqualTo("telefono");
        });
    }

    @Test
    void claveCortaYCorreoRepetidoDicenElCampo() throws Exception {
        mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("corta@test.com", "7000-0000", "123")))
                .andExpect(status().isBadRequest())
                .andExpect(r -> assertThat(r.getResponse().getContentAsString()).contains("Contraseña: debe tener al menos 8 caracteres"));

        String email = "rep." + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
        String json = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(email, "7000-0000", "clave1234")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenants.add(UUID.fromString(objectMapper.readTree(json).get("tenantId").asText()));
        mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(email.toUpperCase(), "7000-0000", "clave1234")))
                .andExpect(status().isConflict())
                .andExpect(r -> assertThat(r.getResponse().getContentAsString()).contains("Correo: ya hay una cuenta"));

        assertThat(eventos()).extracting(e -> e.get("tipo_error"))
                .contains("VALIDACION", "CORREO_EXISTE");
    }

    @Test
    void elFlujoNormalSigueExigiendoElNombreDeLaClinica() throws Exception {
        mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreAdmin":"Dr. Paz","emailAdmin":"normal@test.com","password":"clave1234","planCodigo":"CONSULTORIO"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(r -> assertThat(r.getResponse().getContentAsString()).contains("Nombre de la clínica"));
    }

    @Test
    void elNavegadorSoloPuedeAnotarSusPasos() throws Exception {
        for (String paso : List.of("ABRIO", "EMPEZO", "COMPLETO")) {
            mockMvc.perform(post("/api/v1/publico/registro-eventos").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"paso\":\"%s\",\"intento\":\"%s\",\"prueba\":true}".formatted(paso, intento)))
                    .andExpect(status().isNoContent());
        }
        assertThat(eventos()).extracting(e -> e.get("paso")).containsExactlyInAnyOrder("ABRIO", "EMPEZO");

        TenantContext.set(null, true);
        try {
            EmbudoRegistroService.Embudo e = embudo.embudo(7);
            assertThat(e.pasos()).extracting(EmbudoRegistroService.PasoConteo::paso).contains("ABRIO", "EMPEZO");
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void telefonoDeElSalvadorConOSinGuion() {
        assertThat(com.goram.clinic.tenant.RegistroClinicaService.normalizarTelefono("70001234", Pais.SV)).isEqualTo("7000-1234");
        assertThat(com.goram.clinic.tenant.RegistroClinicaService.normalizarTelefono("7000-1234", Pais.SV)).isEqualTo("7000-1234");
        assertThat(com.goram.clinic.tenant.RegistroClinicaService.normalizarTelefono("+503 2222 3333", Pais.SV)).isEqualTo("2222-3333");
        assertThatThrownBy(() -> com.goram.clinic.tenant.RegistroClinicaService.normalizarTelefono("5000-1234", Pais.SV))
                .isInstanceOf(BadRequestException.class);
        assertThat(com.goram.clinic.tenant.RegistroClinicaService.normalizarTelefono("55 1234 5678", Pais.MX)).isEqualTo("55 1234 5678");
    }

    @Test
    void sinTelefonoNoAvisaConEnlaceRoto() {
        assertThat(AvisoNuevoRegistro.enlaceWhatsapp(null, "SV", "Ana")).isNull();
        assertThat(AvisoNuevoRegistro.enlaceWhatsapp("7000-1234", "SV", "Ana")).startsWith("https://wa.me/50370001234?text=");
    }
}
