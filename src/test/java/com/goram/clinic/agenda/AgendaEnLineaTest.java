package com.goram.clinic.agenda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.suscripcion.AccesoSuscripcion;
import com.goram.clinic.tenancy.TenantContext;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.test.web.servlet.RequestBuilder;

// Agenda en linea de punta a punta contra la base real: solo con el plan
// Clinica se activa; el paciente ve las horas libres de su horario, se agenda,
// la hora desaparece, recibe el correo de confirmacion la manana de la cita,
// confirma o cancela desde su enlace y la hora vuelve a quedar libre.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class AgendaEnLineaTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private AgendaEnLineaService agendaEnLineaService;
    @Autowired
    private AccesoSuscripcion accesoSuscripcion;
    @MockitoBean
    private EmailSender emailSender;

    private UUID tenantId;

    @AfterEach
    void limpiar() {
        TenantContext.set(null, true);
        try {
            if (tenantId != null) {
                for (String tabla : new String[] {"citas", "pacientes", "horarios_atencion", "bloqueos_agenda", "auditoria", "pagos", "usuarios", "suscripciones"}) {
                    jdbcTemplate.update("DELETE FROM " + tabla + " WHERE tenant_id = ?", tenantId);
                }
                jdbcTemplate.update("DELETE FROM tenants WHERE id = ?", tenantId);
            }
            tenantId = null;
        } finally {
            TenantContext.clear();
        }
    }

    private JsonNode json(RequestBuilder r, int esperado) throws Exception {
        var respuesta = mockMvc.perform(r).andReturn().getResponse();
        assertThat(respuesta.getStatus()).as(respuesta.getContentAsString()).isEqualTo(esperado);
        String cuerpo = respuesta.getContentAsString();
        return cuerpo.isBlank() ? null : objectMapper.readTree(cuerpo);
    }

    private void comoSistema(Runnable r) {
        TenantContext.set(null, true);
        try {
            r.run();
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void elPacienteSeAgendaConfirmaYCancelaDesdeSuEnlace() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String email = "agenda-" + sufijo + "@prueba.sv";
        JsonNode registro = json(post("/api/v1/clinicas/registro").contentType(MediaType.APPLICATION_JSON).content("""
                {"nombreClinica":"Clínica Agenda %s","nit":"0614%s","nombreAdmin":"Dra. Agenda","emailAdmin":"%s",
                 "password":"password123","planCodigo":"CONSULTORIO","codigoReferido":null}"""
                .formatted(sufijo, String.format("%010d", Math.floorMod(new java.util.Random().nextLong(), 10_000_000_000L)), email)), 201);
        tenantId = UUID.fromString(registro.get("tenantId").asText());
        // al dia, y el admin atiende pacientes (consultorio)
        comoSistema(() -> jdbcTemplate.update("UPDATE suscripciones SET estado = 'ACTIVA', proxima_fecha_cobro = now() + interval '30 days' WHERE tenant_id = ?", tenantId));
        comoSistema(() -> jdbcTemplate.update("UPDATE usuarios SET atiende_pacientes = true WHERE tenant_id = ?", tenantId));
        accesoSuscripcion.olvidar(tenantId);
        String token = json(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email)), 200).get("token").asText();
        String auth = "Bearer " + token;
        String[] doctor = new String[1];
        comoSistema(() -> doctor[0] = jdbcTemplate.queryForObject("SELECT id::text FROM usuarios WHERE email = ?", String.class, email));

        // horario todos los dias de 8 a 12: manana siempre tiene 8 horas de 30 min
        StringBuilder franjas = new StringBuilder("[");
        for (int d = 1; d <= 7; d++) {
            franjas.append(d > 1 ? "," : "").append("{\"diaSemana\":%d,\"horaInicio\":\"08:00\",\"horaFin\":\"12:00\"}".formatted(d));
        }
        json(put("/api/v1/horarios/" + doctor[0]).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(franjas + "]"), 200);

        String slug = "agenda-prueba-" + sufijo;
        String config = "{\"activa\":true,\"slug\":\"%s\",\"duracionMinutos\":30}".formatted(slug);
        // el plan Consultorio no la incluye
        json(put("/api/v1/agenda-en-linea").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(config), 409);
        comoSistema(() -> jdbcTemplate.update("UPDATE suscripciones SET plan_id = (SELECT id FROM planes WHERE codigo = 'CLINICA') WHERE tenant_id = ?", tenantId));
        JsonNode conf = json(put("/api/v1/agenda-en-linea").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(config), 200);
        assertThat(conf.get("activa").asBoolean()).isTrue();
        assertThat(conf.get("enlace").asText()).endsWith("/agendar/" + slug);

        // la pagina publica: sin token
        JsonNode agenda = json(get("/api/v1/publico/agenda/" + slug), 200);
        assertThat(agenda.get("medicos")).hasSize(1);
        LocalDate manana = LocalDate.now(DisponibilidadService.ZONA).plusDays(1);
        String rutaDisp = "/api/v1/publico/agenda/" + slug + "/disponibilidad?doctorId=" + doctor[0] + "&desde=" + manana + "&dias=1";
        JsonNode dias = json(get(rutaDisp), 200);
        assertThat(dias.get(0).get("horas")).hasSize(8);
        String primera = dias.get(0).get("horas").get(0).asText();

        String reserva = """
                {"doctorId":"%s","fechaHora":"%s","nombre":"Ana Paciente","telefono":"7123-4567","email":"ana-%s@prueba.sv","motivo":"Control"}"""
                .formatted(doctor[0], primera, sufijo);
        JsonNode hecha = json(post("/api/v1/publico/agenda/" + slug + "/citas").contentType(MediaType.APPLICATION_JSON).content(reserva), 201);
        String enlace = hecha.get("token").asText();
        verify(emailSender, atLeastOnce()).enviar(eq("ana-" + sufijo + "@prueba.sv"), contains("agendada"), anyString());
        verify(emailSender, atLeastOnce()).enviar(eq(email), contains("Nueva cita en línea"), anyString());

        // la hora ya no aparece y no se puede tomar dos veces
        assertThat(json(get(rutaDisp), 200).get(0).get("horas")).hasSize(7);
        json(post("/api/v1/publico/agenda/" + slug + "/citas").contentType(MediaType.APPLICATION_JSON)
                .content(reserva.replace("Ana Paciente", "Otro Paciente")), 409);

        // el doctor la ve en su agenda con los datos de contacto
        JsonNode citas = json(get("/api/v1/citas").header("Authorization", auth), 200);
        assertThat(citas).hasSize(1);
        assertThat(citas.get(0).get("origen").asText()).isEqualTo("EN_LINEA");
        assertThat(citas.get(0).get("pacienteTelefono").asText()).isEqualTo("7123-4567");

        // la manana de la cita sale el correo de confirmacion (una sola vez)
        Instant sieteYMedia = manana.atTime(7, 30).atZone(DisponibilidadService.ZONA).toInstant();
        agendaEnLineaService.enviarConfirmacionesDelDia(sieteYMedia);
        verify(emailSender).enviar(eq("ana-" + sufijo + "@prueba.sv"), contains("confirma"), contains("/cita/" + enlace));
        agendaEnLineaService.enviarConfirmacionesDelDia(sieteYMedia);
        verify(emailSender).enviar(eq("ana-" + sufijo + "@prueba.sv"), contains("confirma"), anyString());

        // el paciente confirma desde su enlace
        assertThat(json(get("/api/v1/publico/citas/" + enlace), 200).get("puedeResponder").asBoolean()).isTrue();
        assertThat(json(post("/api/v1/publico/citas/" + enlace + "/confirmar"), 200).get("estado").asText()).isEqualTo("CONFIRMADA");
        JsonNode vista = json(get("/api/v1/citas").header("Authorization", auth), 200).get(0);
        assertThat(vista.get("confirmadaPorPacienteEn").isNull()).isFalse();

        // ...y si cancela, la hora vuelve a estar libre
        assertThat(json(post("/api/v1/publico/citas/" + enlace + "/cancelar"), 200).get("estado").asText()).isEqualTo("CANCELADA");
        assertThat(json(get(rutaDisp), 200).get(0).get("horas")).hasSize(8);
        json(post("/api/v1/publico/citas/" + enlace + "/confirmar"), 409);
        json(get("/api/v1/publico/citas/no-existe"), 404);

        // apagada: la pagina publica deja de existir
        json(put("/api/v1/agenda-en-linea").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(config.replace("true", "false")), 200);
        json(get("/api/v1/publico/agenda/" + slug), 404);
    }

    @Test
    void elEnlaceSeArmaDelNombreSinTildesNiTitulos() {
        assertThat(AgendaEnLineaService.slugDe("Dra. María José Peña")).isEqualTo("maria-jose-pena");
        assertThat(AgendaEnLineaService.slugDe("Clínica San Rafael")).isEqualTo("clinica-san-rafael");
        assertThat(AgendaEnLineaService.slugDe("!!")).isEqualTo("mi-consultorio");
    }
}
