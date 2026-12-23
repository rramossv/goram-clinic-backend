package com.goram.clinic.security;

import com.goram.clinic.auditoria.AuditoriaFilter;
import com.goram.clinic.auditoria.AuditoriaService;
import com.goram.clinic.suscripcion.AccesoSuscripcion;
import com.goram.clinic.suscripcion.SuscripcionAccesoFilter;
import com.goram.clinic.tenancy.TenantContextFilter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtService jwtService) {
        return new JwtAuthenticationFilter(jwtService);
    }

    @Bean
    public TenantContextFilter tenantContextFilter() {
        return new TenantContextFilter();
    }

    // Necesario porque el frontend (Vite, puerto 5173) y el backend (puerto
    // 8080) corren en origenes distintos incluso en desarrollo local.
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                            JwtAuthenticationFilter jwtAuthenticationFilter,
                                            TenantContextFilter tenantContextFilter,
                                            CorsConfigurationSource corsConfigurationSource,
                                            AccesoSuscripcion accesoSuscripcion,
                                            AuditoriaService auditoriaService,
                                            com.fasterxml.jackson.databind.ObjectMapper objectMapper) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Sin token o con token vencido/invalido: 401, no el 403 por defecto.
                // El frontend usa el 401 para cerrar la sesion y pedir login; con 403
                // la app quedaba "logueada" pero fallando en todo tras vencer el JWT.
                // 403 queda reservado para "autenticado pero sin permiso" (rol).
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/clinicas/registro").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/publico/registro-eventos").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/social").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/acceso-social").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/olvide-password").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/restablecer-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/planes").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/recetas/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/invitacion/*").permitAll()
                        // agenda en linea: el paciente se agenda y confirma sin cuenta
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/agenda/*", "/api/v1/publico/agenda/*/disponibilidad").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/publico/agenda/*/citas").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/citas/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/publico/citas/*/confirmar", "/api/v1/publico/citas/*/cancelar").permitAll()
                        // firmado con el API Secret de Wompi (WompiController)
                        .requestMatchers(HttpMethod.POST, "/api/v1/pagos/wompi/webhook").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        // Sin esto, cuando Spring MVC hace forward interno a /error (p.ej.
                        // para devolver un 400 por JSON malformado), Spring Security lo
                        // bloquea con 403 en vez de dejar pasar el codigo de error real.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(tenantContextFilter, JwtAuthenticationFilter.class)
                // sin suscripcion al dia: 402 en todo menos lo necesario para pagar
                .addFilterAfter(new SuscripcionAccesoFilter(accesoSuscripcion), TenantContextFilter.class)
                // quien vio o cambio expedientes, consultas, facturas y personal
                .addFilterAfter(new AuditoriaFilter(auditoriaService, objectMapper), SuscripcionAccesoFilter.class);
        return http.build();
    }
}
