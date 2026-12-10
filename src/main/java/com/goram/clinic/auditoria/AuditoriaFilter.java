package com.goram.clinic.auditoria;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goram.clinic.security.JwtPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.lang.NonNull;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Anota en la auditoria las acciones sobre datos sensibles segun la ruta que
 * atendio la peticion. Corre dentro del contexto de tenant (registrado en
 * SecurityConfig despues del filtro de suscripcion) y solo anota respuestas
 * exitosas. Para las altas lee el id de la respuesta.
 */
public class AuditoriaFilter extends OncePerRequestFilter {

    /** variable: de que variable de la ruta sale el id; null = del cuerpo de la respuesta. */
    record Regla(String metodo, String patron, String accion, String entidad, String variable, String detalle) {
    }

    static final List<Regla> REGLAS = List.of(
            new Regla("GET", "/api/v1/pacientes/{id}", "VER", "PACIENTE", "id", "Abrió la ficha del paciente"),
            new Regla("POST", "/api/v1/pacientes", "CREAR", "PACIENTE", null, "Registró al paciente"),
            new Regla("PUT", "/api/v1/pacientes/{id}", "EDITAR", "PACIENTE", "id", "Editó los datos del paciente"),
            new Regla("PATCH", "/api/v1/pacientes/{id}/activo", "EDITAR", "PACIENTE", "id", "Activó o desactivó al paciente"),
            new Regla("GET", "/api/v1/consultas/por-paciente/{pacienteId}", "VER", "EXPEDIENTE", "pacienteId", "Consultó el historial clínico"),
            new Regla("GET", "/api/v1/consultas/por-cita/{citaId}", "VER", "CONSULTA", "citaId", "Abrió una consulta"),
            new Regla("GET", "/api/v1/consultas/{id}", "VER", "CONSULTA", "id", "Abrió una consulta"),
            new Regla("POST", "/api/v1/consultas", "CREAR", "CONSULTA", null, "Registró una consulta"),
            new Regla("PUT", "/api/v1/consultas/{id}", "EDITAR", "CONSULTA", "id", "Editó una consulta"),
            new Regla("POST", "/api/v1/pacientes/{pacienteId}/archivos", "CREAR", "EXPEDIENTE", "pacienteId", "Subió una foto o archivo al expediente"),
            new Regla("GET", "/api/v1/pacientes/{pacienteId}/archivos/{id}", "VER", "EXPEDIENTE", "pacienteId", "Abrió una foto o archivo del expediente"),
            new Regla("DELETE", "/api/v1/pacientes/{pacienteId}/archivos/{id}", "ELIMINAR", "EXPEDIENTE", "pacienteId", "Eliminó una foto o archivo del expediente"),
            new Regla("POST", "/api/v1/facturas", "CREAR", "FACTURA", null, "Emitió una factura"),
            new Regla("POST", "/api/v1/notas-credito", "ANULAR", "FACTURA", null, "Anuló una factura"),
            new Regla("POST", "/api/v1/usuarios", "CREAR", "USUARIO", null, "Creó un usuario"),
            new Regla("PUT", "/api/v1/usuarios/{id}", "EDITAR", "USUARIO", "id", "Editó un usuario"),
            new Regla("PATCH", "/api/v1/usuarios/{id}/activo", "EDITAR", "USUARIO", "id", "Activó o desactivó un usuario"),
            new Regla("PATCH", "/api/v1/usuarios/{id}/password", "EDITAR", "USUARIO", "id", "Restableció la contraseña de un usuario"),
            new Regla("GET", "/api/v1/exportar/todo", "EXPORTAR", "CLINICA", null, "Descargó toda la información de la clínica"));

    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    public AuditoriaFilter(AuditoriaService auditoria, ObjectMapper json) {
        this.auditoria = auditoria;
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String m = request.getMethod();
        return !request.getRequestURI().startsWith("/api/v1/") || "OPTIONS".equals(m) || "HEAD".equals(m);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        // solo las altas necesitan leer la respuesta (el id nuevo); el resto no se copia
        boolean alta = "POST".equals(request.getMethod());
        ContentCachingResponseWrapper copia = alta ? new ContentCachingResponseWrapper(response) : null;
        try {
            chain.doFilter(request, alta ? copia : response);
        } finally {
            try {
                anotar(request, alta ? copia : response, copia);
            } finally {
                if (copia != null) {
                    copia.copyBodyToResponse();
                }
            }
        }
    }

    private void anotar(HttpServletRequest request, HttpServletResponse response, ContentCachingResponseWrapper copia) {
        int estado = response.getStatus();
        if (estado < 200 || estado >= 300) {
            return;
        }
        Object patron = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (patron == null) {
            return;
        }
        Regla regla = REGLAS.stream()
                .filter(r -> r.metodo().equals(request.getMethod()) && r.patron().equals(patron.toString()))
                .findFirst().orElse(null);
        if (regla == null) {
            return;
        }
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof JwtPrincipal principal)) {
            return;
        }

        UUID entidadId = null;
        UUID pacienteId = null;
        if (regla.variable() != null) {
            @SuppressWarnings("unchecked")
            Map<String, String> vars = (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            entidadId = uuid(vars == null ? null : vars.get(regla.variable()));
        } else if (copia != null) {
            try {
                JsonNode cuerpo = json.readTree(copia.getContentAsByteArray());
                entidadId = uuid(texto(cuerpo, "id"));
                pacienteId = uuid(texto(cuerpo, "pacienteId"));
                if ("ANULAR".equals(regla.accion())) {
                    entidadId = uuid(texto(cuerpo, "facturaId"));
                }
            } catch (IOException | RuntimeException ignorado) {
                // sin cuerpo legible: se anota sin id
            }
        }

        String entidad = regla.entidad();
        if ("PACIENTE".equals(entidad) || "EXPEDIENTE".equals(entidad)) {
            pacienteId = pacienteId != null ? pacienteId : entidadId;
        } else if (pacienteId == null && entidadId != null) {
            pacienteId = auditoria.pacienteDe("CONSULTA".equals(entidad) && "citaId".equals(regla.variable()) ? "CITA" : entidad, entidadId);
        }

        auditoria.registrar(principal.usuarioId(), principal.email(), regla.accion(), entidad, entidadId, pacienteId,
                regla.detalle(), ip(request));
    }

    private static String texto(JsonNode n, String campo) {
        return n != null && n.hasNonNull(campo) ? n.get(campo).asText() : null;
    }

    private static UUID uuid(String s) {
        try {
            return s == null ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String ip(HttpServletRequest request) {
        String reenviada = request.getHeader("X-Forwarded-For");
        String ip = reenviada != null && !reenviada.isBlank() ? reenviada.split(",")[0].trim() : request.getRemoteAddr();
        return ip != null && ip.length() > 64 ? ip.substring(0, 64) : ip;
    }
}
