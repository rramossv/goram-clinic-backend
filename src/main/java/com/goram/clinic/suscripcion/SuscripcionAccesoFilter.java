package com.goram.clinic.suscripcion;

import com.goram.clinic.tenancy.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sin suscripcion al dia el sistema responde 402 en todo, salvo lo necesario
 * para pagar: sesion, suscripcion, planes, datos de la clinica, perfil y ayuda.
 * Corre despues de TenantContextFilter (registrado en SecurityConfig).
 */
public class SuscripcionAccesoFilter extends OncePerRequestFilter {

    private static final List<String> LIBRES = List.of(
            "/api/v1/auth/", "/api/v1/suscripciones", "/api/v1/planes", "/api/v1/publico/",
            "/api/v1/clinicas/registro", "/api/v1/clinica", "/api/v1/asistente", "/api/v1/usuarios/me",
            "/api/v1/pagos/wompi/");

    private final AccesoSuscripcion acceso;

    public SuscripcionAccesoFilter(AccesoSuscripcion acceso) {
        this.acceso = acceso;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String ruta = request.getRequestURI();
        return !ruta.startsWith("/api/v1/") || "OPTIONS".equals(request.getMethod())
                || LIBRES.stream().anyMatch(ruta::startsWith);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        UUID tenant = TenantContext.getTenantId();
        if (tenant != null && !TenantContext.isSuperAdmin() && acceso.requierePago(tenant)) {
            response.setStatus(402);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"timestamp\":\"" + Instant.now() + "\",\"status\":402,\"error\":\"PAGO_REQUERIDO\","
                    + "\"message\":\"Active su suscripción para seguir usando GoRam Clinic.\",\"path\":\"" + request.getRequestURI().replace("\"", "") + "\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
