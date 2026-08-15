package com.goram.clinic.tenancy;

import com.goram.clinic.security.JwtPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.lang.NonNull;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// Tampoco es @Component (ver nota en JwtAuthenticationFilter). Se registra en
// SecurityConfig con addFilterAfter(..., JwtAuthenticationFilter.class) para
// correr despues de que el JWT ya puso el principal en el SecurityContext.
public class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        try {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof JwtPrincipal principal) {
                boolean esSuperAdmin = "SUPER_ADMIN".equals(principal.rol());
                TenantContext.set(principal.tenantId(), esSuperAdmin);
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
