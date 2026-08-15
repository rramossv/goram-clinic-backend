package com.goram.clinic.tenant;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RegistroClinicaService {

    private final TenantRepository tenantRepository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    // El bypass de RLS para este bootstrap se activa en el controlador, ANTES
    // de llamar este metodo: el proxy @Transactional obtiene la conexion (y
    // por tanto TenantAwareDataSource fija las variables de sesion) al entrar
    // aqui, no cuando se ejecuta la primera linea del cuerpo del metodo.
    @Transactional
    public RegistroClinicaResponse registrar(RegistroClinicaRequest request) {
        if (tenantRepository.existsByNit(request.nit())) {
            throw new ConflictException("Ya existe una clinica registrada con el NIT " + request.nit());
        }
        if (usuarioRepository.existsByEmail(request.emailAdmin())) {
            throw new ConflictException("Ya existe un usuario registrado con el email " + request.emailAdmin());
        }

        Tenant tenant = tenantRepository.save(Tenant.builder()
                .nombre(request.nombreClinica())
                .nit(request.nit())
                .nrc(request.nrc())
                .giro(request.giro())
                .build());

        Usuario admin = usuarioRepository.save(Usuario.builder()
                .tenant(tenant)
                .nombre(request.nombreAdmin())
                .email(request.emailAdmin())
                .passwordHash(passwordEncoder.encode(request.password()))
                .rol(Rol.ADMIN_CLINICA)
                .build());

        return new RegistroClinicaResponse(tenant.getId(), tenant.getNombre(), admin.getId(), admin.getEmail());
    }
}
