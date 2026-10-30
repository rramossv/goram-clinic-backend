package com.goram.clinic.usuario;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.plan.LimitesPlanService;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    // SUPER_ADMIN es un rol de sistema (nunca se crea aqui) y PACIENTE
    // pertenece al futuro portal del paciente (fase aparte), no a este
    // endpoint de gestion de personal.
    private static final Set<Rol> ROLES_PERMITIDOS_STAFF =
            EnumSet.of(Rol.ADMIN_CLINICA, Rol.DOCTOR, Rol.RECEPCIONISTA);

    private final UsuarioRepository usuarioRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final LimitesPlanService limitesPlanService;

    @Transactional
    public UsuarioResumen crear(CrearUsuarioRequest request, String rolSolicitante) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador de la clínica puede agregar personal");
        }
        if (!ROLES_PERMITIDOS_STAFF.contains(request.rol())) {
            throw new BadRequestException("Rol no permitido para este endpoint: " + request.rol());
        }
        if (usuarioRepository.existsByEmail(request.email())) {
            throw new ConflictException("Ya existe un usuario registrado con el email " + request.email());
        }
        limitesPlanService.verificarCupoUsuario();
        if (request.rol() == Rol.DOCTOR) {
            limitesPlanService.verificarCupoDoctor();
        }

        Usuario usuario = Usuario.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .nombre(request.nombre())
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .rol(request.rol())
                .atiendePacientes(request.rol() == Rol.DOCTOR)
                .build();

        return UsuarioResumen.from(usuarioRepository.save(usuario));
    }

    @Transactional(readOnly = true)
    public List<UsuarioResumen> listar() {
        return usuarioRepository.findAll().stream()
                .map(UsuarioResumen::from)
                .toList();
    }

    @Transactional
    public UsuarioResumen cambiarActivo(UUID id, boolean activo, String rolSolicitante, UUID usuarioSolicitanteId) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador de la clínica puede activar o desactivar personal");
        }
        if (id.equals(usuarioSolicitanteId)) {
            throw new BadRequestException("No puede activar o desactivar su propio usuario");
        }

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + id));

        if (activo && !usuario.isActivo()) {
            limitesPlanService.verificarCupoUsuario();
            if (usuario.isAtiendePacientes()) {
                limitesPlanService.verificarCupoDoctor();
            }
        }
        usuario.setActivo(activo);

        return UsuarioResumen.from(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioResumen actualizar(UUID id, ActualizarUsuarioRequest request, String rolSolicitante,
                                     UUID usuarioSolicitanteId) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador de la clínica puede editar personal");
        }
        if (!ROLES_PERMITIDOS_STAFF.contains(request.rol())) {
            throw new BadRequestException("Rol no permitido: " + request.rol());
        }
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + id));
        if (id.equals(usuarioSolicitanteId) && usuario.getRol() != request.rol()) {
            throw new BadRequestException("No puede cambiar su propio rol");
        }

        boolean atiende = switch (request.rol()) {
            case DOCTOR -> true;
            case ADMIN_CLINICA -> request.atiendePacientes() != null
                    ? request.atiendePacientes() : usuario.isAtiendePacientes();
            default -> false;
        };
        if (atiende && !usuario.isAtiendePacientes() && usuario.isActivo()) {
            limitesPlanService.verificarCupoDoctor();
        }

        usuario.setNombre(request.nombre().trim());
        usuario.setRol(request.rol());
        usuario.setAtiendePacientes(atiende);
        return UsuarioResumen.from(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioResumen actualizarMiNombre(UUID usuarioId, String nombre) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + usuarioId));
        usuario.setNombre(nombre.trim());
        return UsuarioResumen.from(usuarioRepository.save(usuario));
    }

    @Transactional
    public void cambiarMiPassword(UUID usuarioId, String passwordActual, String passwordNueva) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + usuarioId));

        if (!passwordEncoder.matches(passwordActual, usuario.getPasswordHash())) {
            throw new BadRequestException("La contraseña actual no es correcta");
        }

        usuario.setPasswordHash(passwordEncoder.encode(passwordNueva));
        usuarioRepository.save(usuario);
    }

    // Sin verificar la contrasena anterior a proposito: existe para que un
    // ADMIN_CLINICA desbloquee a un companero de equipo sin depender de un
    // servicio de correo (que este sistema todavia no tiene configurado).
    @Transactional
    public void restablecerPassword(UUID id, String passwordNueva, String rolSolicitante, UUID usuarioSolicitanteId) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador de la clínica puede restablecer la contraseña de otro usuario");
        }
        if (id.equals(usuarioSolicitanteId)) {
            throw new BadRequestException("Para su propia cuenta use «Cambiar mi contraseña» en Mi perfil");
        }

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + id));

        usuario.setPasswordHash(passwordEncoder.encode(passwordNueva));
        usuarioRepository.save(usuario);
    }
}
