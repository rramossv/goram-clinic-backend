package com.goram.clinic.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.tenancy.TenantContext;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// Registro de actividad sobre expedientes y descarga de toda la informacion.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = "pagos.simulados=true")
@AutoConfigureMockMvc
class AuditoriaExportarTest {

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
                for (String t : new String[] {"auditoria", "pacientes", "pagos", "usuarios", "suscripciones"}) {
                    jdbcTemplate.update("DELETE FROM " + t + " WHERE tenant_id = ?", tenantId);
                }
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void quedaRegistradoQuienVioYCambioElExpedienteYSePuedeDescargarTodo() throws Exception {
        String registro = mockMvc.perform(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreClinica":"Clinica Auditoria","nit":"06142000000888","nombreAdmin":"Dra. Auditoria",
                         "emailAdmin":"admin@auditoria-test.sv","password":"password123","planCodigo":"CONSULTORIO"}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(objectMapper.readTree(registro).get("tenantId").asText());
        String token = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@auditoria-test.sv\",\"password\":\"password123\"}")).andReturn().getResponse().getContentAsString())
                .get("token").asText();
        String bearer = "Bearer " + token;
        mockMvc.perform(post("/api/v1/suscripciones/pagar").header("Authorization", bearer)).andExpect(status().isOk());

        String paciente = mockMvc.perform(post("/api/v1/pacientes").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Lucía, \\\"la de prueba\\\" Ramírez\",\"telefono\":\"7000-0000\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String pacienteId = objectMapper.readTree(paciente).get("id").asText();
        mockMvc.perform(get("/api/v1/pacientes/" + pacienteId).header("Authorization", bearer)).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/pacientes/" + pacienteId).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Lucía, \\\"la de prueba\\\" Ramírez\",\"telefono\":\"7000-0001\"}")).andExpect(status().isOk());

        JsonNode eventos = objectMapper.readTree(mockMvc.perform(get("/api/v1/auditoria").param("pacienteId", pacienteId)
                .header("Authorization", bearer)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        List<String> acciones = new ArrayList<>();
        eventos.forEach(e -> acciones.add(e.get("accion").asText()));
        assertThat(acciones).containsExactly("EDITAR", "VER", "CREAR");
        assertThat(eventos.get(0).get("usuario").asText()).isEqualTo("Dra. Auditoria");
        assertThat(eventos.get(0).get("pacienteNombre").asText()).contains("Ramírez");

        byte[] zip = mockMvc.perform(get("/api/v1/exportar/todo").header("Authorization", bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String pacientesCsv = null;
        List<String> hojas = new ArrayList<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                hojas.add(e.getName());
                if (e.getName().equals("pacientes.csv")) pacientesCsv = new String(z.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        assertThat(hojas).containsExactly("pacientes.csv", "citas.csv", "consultas.csv", "facturas.csv");
        // BOM para Excel, y un nombre con coma y comillas queda bien escapado
        assertThat(pacientesCsv).startsWith("﻿Nombre,").contains("\"Lucía, \"\"la de prueba\"\" Ramírez\"");

        JsonNode todos = objectMapper.readTree(mockMvc.perform(get("/api/v1/auditoria").header("Authorization", bearer))
                .andReturn().getResponse().getContentAsString());
        assertThat(todos.get(0).get("accion").asText()).isEqualTo("EXPORTAR");
    }
}
