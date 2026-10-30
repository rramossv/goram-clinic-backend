package com.goram.clinic.admin;

import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Crea la cuenta del dueño de GoRam (SUPER_ADMIN) al arrancar si se definen
 * SUPERADMIN_EMAIL y SUPERADMIN_PASSWORD. Si ya existe no se toca: cambiar la
 * variable no cambia la contraseña de una cuenta creada.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SuperAdminBootstrap implements ApplicationRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaccion;

    @Value("${superadmin.email:}")
    private String email;

    @Value("${superadmin.password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        if (password.length() < 12) {
            log.warn("SUPERADMIN_PASSWORD debe tener al menos 12 caracteres; no se creó la cuenta de administrador");
            return;
        }
        TenantContext.set(null, true);
        try {
            transaccion.executeWithoutResult(t -> {
                if (usuarioRepository.findByEmail(email.trim().toLowerCase()).isPresent()) {
                    return;
                }
                usuarioRepository.save(Usuario.builder()
                        .nombre("Administración GoRam")
                        .email(email.trim().toLowerCase())
                        .passwordHash(passwordEncoder.encode(password))
                        .rol(Rol.SUPER_ADMIN)
                        .build());
                log.info("Cuenta de administrador de GoRam creada: {}", email);
            });
        } finally {
            TenantContext.clear();
        }
    }
}
