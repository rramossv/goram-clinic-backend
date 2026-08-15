package com.goram.clinic.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// No es @Component a proposito: se registra explicitamente como @Bean en
// SecurityConfig y se engancha con addFilterBefore(). Si ademas fuera @Component,
// Spring Boot lo auto-registraria TAMBIEN como filtro de servlet global, y el
// filtro correria dos veces por request.
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIJO_BEARER = "Bearer ";

    private final JwtService jwtService;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(PREFIJO_BEARER)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(PREFIJO_BEARER.length());

        try {
            Claims claims = jwtService.parsearClaims(token);

            UUID usuarioId = UUID.fromString(claims.get("usuarioId", String.class));
            String tenantIdClaim = claims.get("tenantId", String.class);
            UUID tenantId = tenantIdClaim != null ? UUID.fromString(tenantIdClaim) : null;
            String rol = claims.get("rol", String.class);
            String email = claims.getSubject();

            JwtPrincipal principal = new JwtPrincipal(usuarioId, tenantId, email, rol);
            var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + rol));
            var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);

            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
