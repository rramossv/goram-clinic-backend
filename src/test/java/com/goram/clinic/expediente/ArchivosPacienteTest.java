package com.goram.clinic.expediente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.nio.charset.StandardCharsets;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

// Fotos y archivos del expediente: se guarda el tipo real (no el que dice el
// navegador), se limita el peso y otra clinica no los ve.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class ArchivosPacienteTest {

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
            for (UUID t : tenants) {
                for (String tabla : new String[] {"archivos_paciente", "pacientes", "auditoria", "usuarios", "pagos", "suscripciones"}) {
                    jdbcTemplate.update("DELETE FROM " + tabla + " WHERE tenant_id = ?", t);
                }
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", t);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private String clinica(String nombre) throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String email = "arch-" + sufijo + "@test.com";
        String r = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreClinica":"%s","nit":"AR-%s","nombreAdmin":"Dr. Lab","emailAdmin":"%s",
                         "password":"password123","planCodigo":"CONSULTORIO","tipoPractica":"INDIVIDUAL","pais":"SV"}
                        """.formatted(nombre, sufijo, email)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID tenantId = UUID.fromString(objectMapper.readTree(r).get("tenantId").asText());
        tenants.add(tenantId);
        TenantContext.set(null, true);
        try {
            jdbcTemplate.update("UPDATE suscripciones SET estado = 'ACTIVA', proxima_fecha_cobro = now() + interval '30 days' WHERE tenant_id = ?", tenantId);
        } finally {
            TenantContext.clear();
        }
        String sesion = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(sesion).get("token").asText();
    }

    private String paciente(String token) throws Exception {
        String r = mockMvc.perform(post("/api/v1/pacientes").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Rosa Lab\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(r).get("id").asText();
    }

    private static byte[] webp(int tamano) {
        byte[] b = new byte[tamano];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, b, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, b, 8, 4);
        return b;
    }

    @Test
    void fotoComprimidaSeGuardaSeVeYSeElimina() throws Exception {
        String token = clinica("Laboratorio Clinico Uno");
        String pacienteId = paciente(token);
        String base = "/api/v1/pacientes/" + pacienteId + "/archivos";

        // el navegador dice jpeg, pero el contenido es WebP: manda el contenido
        byte[] foto = webp(150 * 1024);
        String r = mockMvc.perform(multipart(base)
                        .file(new MockMultipartFile("archivo", "hemograma.webp", "image/jpeg", foto))
                        .param("descripcion", "  Hemograma completo  ")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode subido = objectMapper.readTree(r);
        assertThat(subido.get("tipoContenido").asText()).isEqualTo("image/webp");
        assertThat(subido.get("tamanoBytes").asInt()).isEqualTo(foto.length);
        assertThat(subido.get("descripcion").asText()).isEqualTo("Hemograma completo");
        assertThat(subido.get("subidoPor").asText()).isEqualTo("Dr. Lab");

        JsonNode lista = objectMapper.readTree(mockMvc.perform(get(base).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).has("contenido")).isFalse();

        String id = subido.get("id").asText();
        byte[] visto = mockMvc.perform(get(base + "/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(visto).isEqualTo(foto);

        // otra clinica no ve ni el paciente ni el archivo
        String otra = clinica("Clinica Ajena");
        mockMvc.perform(get(base + "/" + id).header("Authorization", "Bearer " + otra)).andExpect(status().isNotFound());

        mockMvc.perform(delete(base + "/" + id).header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        assertThat(objectMapper.readTree(mockMvc.perform(get(base).header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString())).isEmpty();
    }

    @Test
    void recepcionSubeFotosPeroNoVeElExpediente() throws Exception {
        String admin = clinica("Laboratorio Clinico Tres");
        String base = "/api/v1/pacientes/" + paciente(admin) + "/archivos";
        String email = "recep-" + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
        mockMvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana Recepcion\",\"email\":\"%s\",\"password\":\"password123\",\"rol\":\"RECEPCIONISTA\"}".formatted(email)))
                .andExpect(status().isCreated());
        String recep = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();

        String r = mockMvc.perform(multipart(base)
                        .file(new MockMultipartFile("archivo", "orina.webp", "image/webp", webp(80 * 1024)))
                        .param("descripcion", "Examen de orina que trajo el paciente")
                        .header("Authorization", "Bearer " + recep))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(r).get("id").asText();
        assertThat(objectMapper.readTree(r).get("subidoPor").asText()).isEqualTo("Ana Recepcion");

        mockMvc.perform(get(base).header("Authorization", "Bearer " + recep)).andExpect(status().isForbidden());
        mockMvc.perform(get(base + "/" + id).header("Authorization", "Bearer " + recep)).andExpect(status().isForbidden());
        mockMvc.perform(delete(base + "/" + id).header("Authorization", "Bearer " + recep)).andExpect(status().isForbidden());

        // el medico si la ve
        assertThat(objectMapper.readTree(mockMvc.perform(get(base).header("Authorization", "Bearer " + admin))
                .andReturn().getResponse().getContentAsString())).hasSize(1);
    }

    @Test
    void rechazaArchivosQueNoSonFotoOPdfYFotosSinOptimizar() throws Exception {
        String token = clinica("Laboratorio Clinico Dos");
        String base = "/api/v1/pacientes/" + paciente(token) + "/archivos";

        mockMvc.perform(multipart(base)
                        .file(new MockMultipartFile("archivo", "virus.jpg", "image/jpeg", "<script>alert(1)</script>".getBytes()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(multipart(base)
                        .file(new MockMultipartFile("archivo", "enorme.webp", "image/webp", webp(1024 * 1024 + 1)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        byte[] pdf = ("%PDF-1.4\n" + "x".repeat(2000)).getBytes(StandardCharsets.US_ASCII);
        mockMvc.perform(multipart(base)
                        .file(new MockMultipartFile("archivo", "resultado.pdf", "application/pdf", pdf))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());
    }
}
