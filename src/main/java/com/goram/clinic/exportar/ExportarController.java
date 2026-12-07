package com.goram.clinic.exportar;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.security.JwtPrincipal;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Toda la informacion de la clinica en un .zip de hojas CSV que Excel abre
 * directo (UTF-8 con BOM). Es lo que prometen los Terminos al terminar el
 * servicio y lo que un medico espera: sus datos son suyos. La descarga queda
 * en la auditoria (AuditoriaFilter).
 */
@RestController
@RequestMapping("/api/v1/exportar")
@RequiredArgsConstructor
public class ExportarController {

    // fechas en la hora de la clinica que descarga (una peticion por hilo)
    private static final ThreadLocal<ZoneId> ZONA = ThreadLocal.withInitial(() -> ZoneId.of("America/El_Salvador"));
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @GetMapping("/todo")
    public ResponseEntity<byte[]> todo(@AuthenticationPrincipal JwtPrincipal principal) throws IOException {
        if (!"ADMIN_CLINICA".equals(principal.rol())) {
            throw new ForbiddenException("Solo el administrador de la clínica puede descargar toda la información");
        }
        String zona = jdbc.queryForObject("SELECT zona_horaria FROM tenants WHERE id = ?", String.class,
                com.goram.clinic.tenancy.TenantContext.getTenantId());
        ZONA.set(com.goram.clinic.tenant.Pais.zona(zona));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            hoja(zip, "pacientes.csv", List.of("Nombre", "Documento", "Fecha de nacimiento", "Sexo", "Tipo de sangre", "Teléfono", "Correo",
                    "Dirección", "Alergias", "Antecedentes", "Medicamentos actuales", "Activo", "Registrado"), pacientes());
            hoja(zip, "citas.csv", List.of("Fecha y hora", "Paciente", "Médico", "Duración (min)", "Motivo", "Estado"), citas());
            hoja(zip, "consultas.csv", List.of("Fecha", "Paciente", "Médico", "Motivo", "Historia de la enfermedad", "Examen físico",
                    "Presión", "FC", "FR", "Temperatura", "SatO2", "Peso (kg)", "Talla (cm)", "Glucosa", "Diagnósticos", "Impresión clínica",
                    "Receta", "Indicaciones", "Próximo control", "Código de verificación"), consultas());
            hoja(zip, "facturas.csv", List.of("Fecha", "Número interno", "Paciente", "Tipo", "Detalle", "Subtotal", "IVA", "Total", "Estado"), facturas());
        }
        String nombre = "goram-clinic-" + LocalDate.now(ZONA.get()) + ".zip";
        ZONA.remove();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(bytes.toByteArray());
    }

    private List<List<Object>> pacientes() {
        return filas("""
                select nombre, documento_identidad, fecha_nacimiento, sexo, tipo_sangre, telefono, email, direccion, alergias,
                       antecedentes, medicamentos_actuales, case when activo then 'Sí' else 'No' end, creado_en
                from pacientes order by nombre""");
    }

    private List<List<Object>> citas() {
        return filas("""
                select c.fecha_hora, p.nombre, u.nombre, c.duracion_minutos, c.motivo, c.estado
                from citas c join pacientes p on p.id = c.paciente_id join usuarios u on u.id = c.doctor_id
                order by c.fecha_hora desc""");
    }

    private List<List<Object>> consultas() {
        List<List<Object>> r = new ArrayList<>();
        jdbc.query("""
                select ci.fecha_hora, p.nombre as paciente, u.nombre as medico, co.motivo_consulta, co.notas, co.examen_fisico,
                       co.presion_sistolica, co.presion_diastolica, co.frecuencia_cardiaca, co.frecuencia_respiratoria,
                       co.temperatura, co.saturacion_o2, co.peso_kg, co.talla_cm, co.glucosa_mg_dl,
                       co.diagnosticos::text as dx, co.diagnostico, co.receta_items::text as rx, co.receta, co.indicaciones,
                       co.proximo_control, co.codigo_verificacion
                from consultas co join citas ci on ci.id = co.cita_id
                join pacientes p on p.id = ci.paciente_id join usuarios u on u.id = ci.doctor_id
                order by ci.fecha_hora desc""", rs -> {
            Object sis = rs.getObject("presion_sistolica");
            Object dia = rs.getObject("presion_diastolica");
            String rx = receta(rs.getString("rx"));
            String recetaLibre = rs.getString("receta");
            r.add(List.of(
                    nulo(rs.getObject("fecha_hora")), nulo(rs.getString("paciente")), nulo(rs.getString("medico")),
                    nulo(rs.getString("motivo_consulta")), nulo(rs.getString("notas")), nulo(rs.getString("examen_fisico")),
                    sis != null && dia != null ? sis + "/" + dia : "",
                    nulo(rs.getObject("frecuencia_cardiaca")), nulo(rs.getObject("frecuencia_respiratoria")), nulo(rs.getObject("temperatura")),
                    nulo(rs.getObject("saturacion_o2")), nulo(rs.getObject("peso_kg")), nulo(rs.getObject("talla_cm")), nulo(rs.getObject("glucosa_mg_dl")),
                    diagnosticos(rs.getString("dx")), nulo(rs.getString("diagnostico")),
                    rx.isEmpty() ? nulo(recetaLibre) : rx, nulo(rs.getString("indicaciones")),
                    nulo(rs.getObject("proximo_control")), nulo(rs.getString("codigo_verificacion"))));
        });
        return r;
    }

    private List<List<Object>> facturas() {
        return filas("""
                select f.creado_en, upper(left(f.id::text, 8)), p.nombre, case when f.tipo_dte = 'FE' then 'Electrónica' else 'Interna' end,
                       (select string_agg(i.cantidad || ' x ' || i.descripcion, '; ' order by i.descripcion) from factura_items i where i.factura_id = f.id),
                       f.subtotal, f.iva, f.total, f.estado
                from facturas f join pacientes p on p.id = f.paciente_id order by f.creado_en desc""");
    }

    private List<List<Object>> filas(String sql) {
        List<List<Object>> r = new ArrayList<>();
        jdbc.query(sql, rs -> {
            int n = rs.getMetaData().getColumnCount();
            List<Object> fila = new ArrayList<>(n);
            for (int i = 1; i <= n; i++) {
                fila.add(nulo(rs.getObject(i)));
            }
            r.add(fila);
        });
        return r;
    }

    private String diagnosticos(String jsonTexto) {
        StringBuilder s = new StringBuilder();
        for (JsonNode d : arbol(jsonTexto)) {
            if (!s.isEmpty()) s.append("; ");
            String codigo = d.path("codigo").asText("");
            s.append(d.path("descripcion").asText("")).append(codigo.isBlank() ? "" : " (" + codigo + ")");
        }
        return s.toString();
    }

    private String receta(String jsonTexto) {
        StringBuilder s = new StringBuilder();
        for (JsonNode m : arbol(jsonTexto)) {
            if (!s.isEmpty()) s.append("; ");
            s.append(m.path("medicamento").asText(""));
            for (String campo : new String[] {"dosis", "frecuencia", "duracion"}) {
                String v = m.path(campo).asText("");
                if (!v.isBlank() && !"null".equals(v)) s.append(", ").append(v);
            }
        }
        return s.toString();
    }

    private JsonNode arbol(String jsonTexto) {
        try {
            return jsonTexto == null ? json.createArrayNode() : json.readTree(jsonTexto);
        } catch (IOException e) {
            return json.createArrayNode();
        }
    }

    private static Object nulo(Object o) {
        if (o == null) return "";
        if (o instanceof java.sql.Timestamp ts) return ts.toInstant().atZone(ZONA.get()).format(FECHA_HORA);
        if (o instanceof OffsetDateTime odt) return odt.atZoneSameInstant(ZONA.get()).format(FECHA_HORA);
        if (o instanceof java.time.Instant i) return i.atZone(ZONA.get()).format(FECHA_HORA);
        return o;
    }

    private static void hoja(ZipOutputStream zip, String nombre, List<String> encabezado, List<List<Object>> filas) throws IOException {
        StringBuilder csv = new StringBuilder("﻿");
        linea(csv, new ArrayList<>(encabezado));
        filas.forEach(f -> linea(csv, f));
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void linea(StringBuilder csv, List<?> celdas) {
        for (int i = 0; i < celdas.size(); i++) {
            if (i > 0) csv.append(',');
            String v = String.valueOf(celdas.get(i));
            // evita que Excel interprete un texto como formula
            if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+(\\.\\d+)?")) {
                v = "'" + v;
            }
            boolean comillas = v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r");
            csv.append(comillas ? '"' + v.replace("\"", "\"\"") + '"' : v);
        }
        csv.append("\r\n");
    }
}
