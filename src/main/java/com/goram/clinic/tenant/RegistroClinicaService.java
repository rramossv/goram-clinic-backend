package com.goram.clinic.tenant;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.plan.PlanRepository;
import com.goram.clinic.referido.BilleteraService;
import com.goram.clinic.suscripcion.PruebaGratis;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.security.SecureRandom;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RegistroClinicaService {

    private final TenantRepository tenantRepository;
    private final UsuarioRepository usuarioRepository;
    private final PlanRepository planRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PasswordEncoder passwordEncoder;
    private final BilleteraService billetera;
    private final com.goram.clinic.auth.social.IdentidadSocialService identidades;

    // El bypass de RLS para este bootstrap se activa en el controlador, ANTES
    // de llamar este metodo: el proxy @Transactional obtiene la conexion (y
    // por tanto TenantAwareDataSource fija las variables de sesion) al entrar
    // aqui, no cuando se ejecuta la primera linea del cuerpo del metodo.
    /** IP y navegador de quien se registra (los pone el controlador); null desde la demo o las pruebas. */
    public record Navegador(String ip, String userAgent) {
    }

    @Transactional
    public RegistroClinicaResponse registrar(RegistroClinicaRequest request) {
        return registrar(request, null);
    }

    @Transactional
    public RegistroClinicaResponse registrar(RegistroClinicaRequest request, Navegador navegador) {
        boolean social = request.idTokenSocial() != null && !request.idTokenSocial().isBlank();
        String email = request.emailAdmin();
        String password = request.password();
        if (social) {
            // el correo es el que el proveedor verifico, no el que venga en el formulario
            email = identidades.verificar(request.proveedorSocial(), request.idTokenSocial(), null).email();
            // contrasena al azar: puede crear una con "Olvide mi contrasena" si algun dia la quiere
            password = java.util.UUID.randomUUID() + "-" + java.util.UUID.randomUUID();
        } else if (password == null || password.isBlank()) {
            throw new BadRequestException("La contraseña es obligatoria");
        }
        boolean prueba = Boolean.TRUE.equals(request.prueba());
        String telefono = request.telefono() == null || request.telefono().isBlank() ? null : request.telefono().trim();
        if (prueba && telefono == null) {
            throw new BadRequestException("El teléfono es obligatorio para la prueba gratis");
        }
        String nit = request.nit() == null || request.nit().isBlank() ? null : request.nit().trim();
        if (nit != null && tenantRepository.existsByNit(nit)) {
            throw new ConflictException("Ya existe una clínica registrada con el NIT " + nit);
        }
        if (usuarioRepository.existsByEmail(email) || (social && usuarioRepository.existsByEmailIgnoreCase(email))) {
            throw new ConflictException("Ya existe un usuario registrado con el email " + email);
        }

        Plan plan = planRepository.findByCodigo(request.planCodigo())
                .filter(Plan::isActivo)
                .orElseThrow(() -> new BadRequestException("Plan no válido: " + request.planCodigo()));

        TipoPractica tipoPractica = request.tipoPractica() != null ? request.tipoPractica() : TipoPractica.CLINICA;
        // En un consultorio individual el admin ES el doctor; en una clinica es
        // opcional (dueno-medico vs. administrador que no atiende).
        boolean adminAtiende = tipoPractica == TipoPractica.INDIVIDUAL
                || Boolean.TRUE.equals(request.adminAtiendePacientes());

        // un codigo que no exista no impide registrarse: simplemente no cuenta como invitada
        Tenant invita = request.codigoReferido() == null || request.codigoReferido().isBlank() ? null
                : tenantRepository.findByCodigoReferido(request.codigoReferido().trim().toUpperCase()).orElse(null);

        Tenant tenant = tenantRepository.save(Tenant.builder()
                .nombre(request.nombreClinica())
                .nit(nit)
                .nrc(request.nrc())
                .giro(request.giro())
                .telefono(telefono)
                .tipoPractica(tipoPractica)
                .pais(request.pais() != null ? request.pais() : Pais.SV)
                .zonaHoraria((request.pais() != null ? request.pais() : Pais.SV).zonaValida(request.zonaHoraria()))
                .codigoReferido(codigoNuevo())
                .referidoPor(invita == null ? null : invita.getId())
                .metaFbp(recortar(request.fbp(), 255))
                .metaFbc(recortar(request.fbc(), 500))
                .metaIp(navegador == null ? null : recortar(navegador.ip(), 64))
                .metaUserAgent(navegador == null ? null : recortar(navegador.userAgent(), 500))
                .origenCampana(recortar(request.origen(), 500))
                .build());
        if (invita != null) {
            billetera.registrarInvitacion(invita.getId(), tenant.getId(), tenant.getNombre());
        }

        Usuario admin = usuarioRepository.save(Usuario.builder()
                .tenant(tenant)
                .nombre(request.nombreAdmin())
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .rol(Rol.ADMIN_CLINICA)
                .atiendePacientes(adminAtiende)
                .build());

        // PENDIENTE_PAGO hasta que se procese el primer cobro (POST
        // /api/v1/suscripciones/pagar). En la prueba gratis el cobro se corre
        // al fin del dia 7: asi el job no la suspende antes de tiempo.
        Instant pruebaHasta = prueba ? PruebaGratis.finDePrueba(tenant.getZonaHoraria(), Instant.now()) : null;
        Suscripcion suscripcion = suscripcionRepository.save(Suscripcion.builder()
                .tenant(tenant)
                .plan(plan)
                .proximaFechaCobro(prueba ? pruebaHasta : Instant.now())
                .pruebaHasta(pruebaHasta)
                .build());

        return new RegistroClinicaResponse(
                tenant.getId(),
                tenant.getNombre(),
                admin.getId(),
                admin.getEmail(),
                suscripcion.getId(),
                plan.getCodigo(),
                suscripcion.getEstado().name());
    }

    private static String recortar(String valor, int max) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }

    // sin letras que se confundan al dictarlo (0/O, 1/I/L)
    private static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom AZAR = new SecureRandom();

    private String codigoNuevo() {
        String codigo;
        do {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
            }
            codigo = sb.toString();
        } while (tenantRepository.existsByCodigoReferido(codigo));
        return codigo;
    }
}
