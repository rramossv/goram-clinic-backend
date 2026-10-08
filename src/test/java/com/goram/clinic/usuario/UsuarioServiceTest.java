package com.goram.clinic.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.plan.LimitesPlanService;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

// Cubre las barreras de gestion de personal: quien puede crear/desactivar/
// restablecer, y que nadie pueda auto-desbloquearse ni escalar su propio
// rol saltandose a un ADMIN_CLINICA. Ver CLAUDE.md seccion 8 (control de
// acceso estricto).
@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private TenantRepository tenantRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private LimitesPlanService limitesPlanService;

    private UsuarioService usuarioService;

    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        usuarioService = new UsuarioService(usuarioRepository, tenantRepository, passwordEncoder, limitesPlanService);
        TenantContext.set(tenantId, false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Usuario usuario(UUID id, String passwordHash) {
        return Usuario.builder().id(id).nombre("Alguien").email("alguien@x.com")
                .passwordHash(passwordHash).rol(Rol.DOCTOR).activo(true).build();
    }

    // --- crear ---

    @Test
    void soloAdminClinicaPuedeCrearPersonal() {
        CrearUsuarioRequest request = new CrearUsuarioRequest("Nueva", "nueva@x.com", "password123", Rol.DOCTOR);

        assertThatThrownBy(() -> usuarioService.crear(request, "DOCTOR"))
                .isInstanceOf(ForbiddenException.class);

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void noSePuedeCrearUnSegundoUsuarioConElMismoEmail() {
        CrearUsuarioRequest request = new CrearUsuarioRequest("Nueva", "existente@x.com", "password123", Rol.DOCTOR);
        when(usuarioRepository.existsByEmail("existente@x.com")).thenReturn(true);

        assertThatThrownBy(() -> usuarioService.crear(request, "ADMIN_CLINICA"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void crearPersonalFuncionaParaUnAdminClinica() {
        CrearUsuarioRequest request = new CrearUsuarioRequest("Nueva", "nueva@x.com", "password123", Rol.DOCTOR);
        when(usuarioRepository.existsByEmail("nueva@x.com")).thenReturn(false);
        when(tenantRepository.getReferenceById(tenantId)).thenReturn(Tenant.builder().id(tenantId).build());
        when(passwordEncoder.encode("password123")).thenReturn("hash-simulado");
        when(usuarioRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UsuarioResumen resumen = usuarioService.crear(request, "ADMIN_CLINICA");

        assertThat(resumen.email()).isEqualTo("nueva@x.com");
        assertThat(resumen.activo()).isTrue();
    }

    // --- cambiarActivo ---

    @Test
    void soloAdminClinicaPuedeDesactivarPersonal() {
        UUID otroId = UUID.randomUUID();

        assertThatThrownBy(() -> usuarioService.cambiarActivo(otroId, false, "DOCTOR", UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void nadiePuedeDesactivarseASiMismo() {
        UUID miId = UUID.randomUUID();

        assertThatThrownBy(() -> usuarioService.cambiarActivo(miId, false, "ADMIN_CLINICA", miId))
                .isInstanceOf(BadRequestException.class);
    }

    // --- cambiarMiPassword ---

    @Test
    void rechazaCambioDeClaveSiLaActualNoCoincide() {
        UUID miId = UUID.randomUUID();
        Usuario yo = usuario(miId, "hash-actual");
        when(usuarioRepository.findById(miId)).thenReturn(Optional.of(yo));
        when(passwordEncoder.matches("clave-incorrecta", "hash-actual")).thenReturn(false);

        assertThatThrownBy(() -> usuarioService.cambiarMiPassword(miId, "clave-incorrecta", "claveNueva123"))
                .isInstanceOf(BadRequestException.class);

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void permiteCambiarLaClavePropiaConLaClaveActualCorrecta() {
        UUID miId = UUID.randomUUID();
        Usuario yo = usuario(miId, "hash-actual");
        when(usuarioRepository.findById(miId)).thenReturn(Optional.of(yo));
        when(passwordEncoder.matches("clave-correcta", "hash-actual")).thenReturn(true);
        when(passwordEncoder.encode("claveNueva123")).thenReturn("hash-nuevo");

        usuarioService.cambiarMiPassword(miId, "clave-correcta", "claveNueva123");

        assertThat(yo.getPasswordHash()).isEqualTo("hash-nuevo");
        verify(usuarioRepository).save(yo);
    }

    @Test
    void cambiarMiPasswordFallaSiElUsuarioNoExiste() {
        UUID id = UUID.randomUUID();
        when(usuarioRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usuarioService.cambiarMiPassword(id, "x", "claveNueva123"))
                .isInstanceOf(NotFoundException.class);
    }

    // --- restablecerPassword (admin resetea a un companero, sin email) ---

    @Test
    void soloAdminClinicaPuedeRestablecerLaClaveDeOtro() {
        UUID otroId = UUID.randomUUID();

        assertThatThrownBy(() ->
                usuarioService.restablecerPassword(otroId, "claveNueva123", "DOCTOR", UUID.randomUUID()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void unAdminNoPuedeUsarEsteEndpointParaSuPropiaCuenta() {
        UUID miId = UUID.randomUUID();

        assertThatThrownBy(() ->
                usuarioService.restablecerPassword(miId, "claveNueva123", "ADMIN_CLINICA", miId))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void restablecerNoRequiereConocerLaClaveAnterior() {
        UUID companeroId = UUID.randomUUID();
        Usuario companero = usuario(companeroId, "hash-viejo-desconocido");
        when(usuarioRepository.findById(companeroId)).thenReturn(Optional.of(companero));
        when(passwordEncoder.encode("claveAsignada789")).thenReturn("hash-asignado");

        usuarioService.restablecerPassword(companeroId, "claveAsignada789", "ADMIN_CLINICA", UUID.randomUUID());

        assertThat(companero.getPasswordHash()).isEqualTo("hash-asignado");
        verify(usuarioRepository).save(companero);
        // a diferencia de cambiarMiPassword, aqui nunca se compara contra un hash anterior
        verify(passwordEncoder, never()).matches(eq("hash-viejo-desconocido"), any());
    }
}
