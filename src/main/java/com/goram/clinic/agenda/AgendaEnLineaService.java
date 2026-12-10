package com.goram.clinic.agenda;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.notificacion.EmailSender;
import com.goram.clinic.notificacion.push.PushService;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.plan.LimitesPlanService;
import com.goram.clinic.suscripcion.AccesoSuscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.EstadoTenant;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import com.goram.clinic.usuario.UsuarioRepository;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Agenda en linea (planes Clinica y Clinica Plus): el paciente elige medico,
 * dia y hora desde el enlace publico de la clinica, y la manana de su cita
 * recibe un correo para confirmar o cancelar. Todo lo publico resuelve primero
 * la clinica (como sistema) y despues trabaja con el contexto de ESA clinica,
 * para que la RLS siga aislando los datos.
 */
@Service
@Slf4j
public class AgendaEnLineaService {

    static final int DIAS_MAXIMOS = 60;
    static final int MINUTOS_ANTICIPACION = 60;
    static final int PENDIENTES_MAXIMAS = 3;
    static final LocalTime HORA_CONFIRMACIONES = LocalTime.of(7, 0);

    private final TenantRepository tenantRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final UsuarioRepository usuarioRepository;
    private final HorarioAtencionRepository horarioRepository;
    private final BloqueoAgendaRepository bloqueoRepository;
    private final CitaRepository citaRepository;
    private final PacienteRepository pacienteRepository;
    private final LimitesPlanService limitesPlanService;
    private final AccesoSuscripcion accesoSuscripcion;
    private final EmailSender emailSender;
    private final PushService pushService;
    private final TransactionTemplate tx;
    private final String frontendUrl;

    public AgendaEnLineaService(TenantRepository tenantRepository, SuscripcionRepository suscripcionRepository,
                                UsuarioRepository usuarioRepository, HorarioAtencionRepository horarioRepository,
                                BloqueoAgendaRepository bloqueoRepository, CitaRepository citaRepository,
                                PacienteRepository pacienteRepository, LimitesPlanService limitesPlanService,
                                AccesoSuscripcion accesoSuscripcion, EmailSender emailSender, PushService pushService,
                                PlatformTransactionManager transactionManager,
                                @Value("${frontend.url:http://localhost:5173}") String frontendUrl) {
        this.tenantRepository = tenantRepository;
        this.suscripcionRepository = suscripcionRepository;
        this.usuarioRepository = usuarioRepository;
        this.horarioRepository = horarioRepository;
        this.bloqueoRepository = bloqueoRepository;
        this.citaRepository = citaRepository;
        this.pacienteRepository = pacienteRepository;
        this.limitesPlanService = limitesPlanService;
        this.accesoSuscripcion = accesoSuscripcion;
        this.emailSender = emailSender;
        this.pushService = pushService;
        this.tx = new TransactionTemplate(transactionManager);
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    // ---------------------------------------------------------------- tipos

    public record MedicoAgenda(UUID id, String nombre, String especialidad, int franjas) {
    }

    public record Configuracion(boolean planIncluye, boolean activa, String slug, String slugSugerido,
                                int duracionMinutos, String enlace, List<MedicoAgenda> medicos) {
    }

    public record AgendaPublica(String clinica, String logo, String telefono, String direccion,
                                int duracionMinutos, List<MedicoAgenda> medicos, String pais, String zonaHoraria) {
    }

    public record DiaDisponible(LocalDate fecha, List<Instant> horas) {
    }

    public record Reserva(UUID doctorId, Instant fechaHora, String nombre, String telefono, String email,
                          String motivo, String sitioWeb) {
    }

    public record ReservaHecha(String token, Instant fechaHora, int duracionMinutos, String doctor, String clinica,
                               String direccion, String telefonoClinica, String email) {
    }

    public record CitaDelPaciente(String paciente, String clinica, String logo, String direccion, String telefonoClinica,
                                  String doctor, Instant fechaHora, int duracionMinutos, String estado,
                                  boolean puedeResponder, Instant confirmadaEn, String zonaHoraria) {
    }

    // ------------------------------------------------------------ contextos

    private <T> T comoSistema(Supplier<T> trabajo) {
        TenantContext.set(null, true);
        try {
            return tx.execute(s -> trabajo.get());
        } finally {
            TenantContext.clear();
        }
    }

    private <T> T comoClinica(UUID tenantId, Supplier<T> trabajo) {
        TenantContext.set(tenantId, false);
        try {
            return tx.execute(s -> trabajo.get());
        } finally {
            TenantContext.clear();
        }
    }

    private boolean planIncluye(UUID tenantId) {
        return suscripcionRepository.findByTenantId(tenantId)
                .map(s -> s.getPlan().isIncluyeAgendaEnLinea())
                .orElse(false);
    }

    static boolean atiende(Usuario u) {
        return u.isActivo() && (u.getRol() == Rol.DOCTOR || u.isAtiendePacientes());
    }

    private String enlace(String slug) {
        return slug == null ? null : frontendUrl + "/agendar/" + slug;
    }

    String enlacePaciente(Cita cita) {
        return frontendUrl + "/cita/" + cita.getTokenPaciente();
    }

    static String slugDe(String texto) {
        String sinTildes = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = sinTildes.toLowerCase(Locale.ROOT)
                .replaceAll("\\b(dr|dra|doctor|doctora|lic)\\b\\.?", " ")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.length() > 50) {
            slug = slug.substring(0, 50).replaceAll("-+$", "");
        }
        return slug.length() < 3 ? "mi-consultorio" : slug;
    }

    private List<MedicoAgenda> medicos(UUID tenantId, boolean soloConHorario) {
        List<HorarioAtencion> horario = horarioRepository.findAllByOrderByDiaSemanaAscHoraInicioAsc();
        return usuarioRepository.findByTenant_IdAndActivoTrueOrderByNombreAsc(tenantId).stream()
                .filter(AgendaEnLineaService::atiende)
                .map(u -> new MedicoAgenda(u.getId(), u.getNombre(), u.getEspecialidad(),
                        (int) horario.stream().filter(h -> h.getDoctor().getId().equals(u.getId())).count()))
                .filter(m -> !soloConHorario || m.franjas() > 0)
                .toList();
    }

    // ------------------------------------------------- configuracion (panel)

    /** Corre con el contexto de la clinica que ya fijo el filtro JWT. */
    public Configuracion configuracion() {
        UUID tenantId = TenantContext.getTenantId();
        return tx.execute(s -> {
            Tenant t = tenantRepository.findById(tenantId).orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
            return new Configuracion(planIncluye(tenantId), t.isAgendaActiva(), t.getAgendaSlug(), slugDe(t.getNombre()),
                    t.getAgendaDuracionMinutos(), enlace(t.getAgendaSlug()), medicos(tenantId, false));
        });
    }

    public Configuracion actualizar(boolean activa, String slugPedido, int duracion) {
        UUID tenantId = TenantContext.getTenantId();
        String slug = slugPedido == null ? "" : slugPedido.trim().toLowerCase(Locale.ROOT);
        if (!slug.matches("^[a-z0-9]+(-[a-z0-9]+)*$") || slug.length() < 3 || slug.length() > 60) {
            throw new BadRequestException("El enlace solo puede llevar letras sin tildes, números y guiones (de 3 a 60).");
        }
        if (duracion < 10 || duracion > 120) {
            throw new BadRequestException("La duración de cada cita debe estar entre 10 y 120 minutos.");
        }
        // el slug es unico entre TODAS las clinicas: se revisa como sistema
        boolean ocupado = comoSistemaSinLimpiar(() -> tenantRepository.existsByAgendaSlugAndIdNot(slug, tenantId), tenantId);
        if (ocupado) {
            throw new ConflictException("Ese enlace ya lo usa otra clínica. Pruebe con otro.");
        }
        tx.executeWithoutResult(s -> {
            if (activa && !planIncluye(tenantId)) {
                throw new ConflictException("La agenda en línea viene en el plan Clínica. Cambie de plan para activarla.");
            }
            Tenant t = tenantRepository.findById(tenantId).orElseThrow(() -> new NotFoundException("Clínica no encontrada"));
            t.setAgendaActiva(activa);
            t.setAgendaSlug(slug);
            t.setAgendaDuracionMinutos((short) duracion);
            tenantRepository.save(t);
        });
        return configuracion();
    }

    /** Una consulta como sistema en medio de una peticion de clinica: restaura el contexto al terminar. */
    private <T> T comoSistemaSinLimpiar(Supplier<T> trabajo, UUID tenantId) {
        TenantContext.set(null, true);
        try {
            return tx.execute(s -> trabajo.get());
        } finally {
            TenantContext.set(tenantId, false);
        }
    }

    // ------------------------------------------------------ agenda publica

    private UUID clinicaPublica(String slug) {
        return comoSistema(() -> {
            Tenant t = tenantRepository.findByAgendaSlug(slug == null ? "" : slug.trim().toLowerCase(Locale.ROOT))
                    .orElseThrow(AgendaEnLineaService::noDisponible);
            if (!t.isAgendaActiva() || t.getEstado() != EstadoTenant.ACTIVO || !planIncluye(t.getId())
                    || accesoSuscripcion.requierePago(t.getId())) {
                throw noDisponible();
            }
            return t.getId();
        });
    }

    private static NotFoundException noDisponible() {
        return new NotFoundException("Esta agenda no está disponible. Comuníquese directamente con la clínica.");
    }

    public AgendaPublica agendaPublica(String slug) {
        UUID tenantId = clinicaPublica(slug);
        return comoClinica(tenantId, () -> {
            Tenant t = tenantRepository.findById(tenantId).orElseThrow(AgendaEnLineaService::noDisponible);
            return new AgendaPublica(t.getNombre(), t.getLogoImagen(), t.getTelefono(), t.getDireccion(),
                    t.getAgendaDuracionMinutos(), medicos(tenantId, true), t.getPais().name(), t.getZonaHoraria());
        });
    }

    public List<DiaDisponible> disponibilidad(String slug, UUID doctorId, LocalDate desde, int dias) {
        UUID tenantId = clinicaPublica(slug);
        return comoClinica(tenantId, () -> {
            Tenant t = tenantRepository.findById(tenantId).orElseThrow(AgendaEnLineaService::noDisponible);
            Usuario medico = medicoPublico(tenantId, doctorId);
            return calcular(medico.getId(), t.getAgendaDuracionMinutos(), desde, dias, Instant.now(), t.zona());
        });
    }

    private Usuario medicoPublico(UUID tenantId, UUID doctorId) {
        return usuarioRepository.findById(doctorId)
                .filter(u -> u.getTenant().getId().equals(tenantId) && atiende(u))
                .orElseThrow(() -> new NotFoundException("Ese médico no tiene agenda en línea."));
    }

    /** Horas libres: las del horario de atencion, sin citas, sin bloqueos y con al menos una hora de anticipacion. */
    List<DiaDisponible> calcular(UUID doctorId, int duracion, LocalDate desdePedido, int diasPedidos, Instant ahora) {
        return calcular(doctorId, duracion, desdePedido, diasPedidos, ahora, DisponibilidadService.ZONA);
    }

    List<DiaDisponible> calcular(UUID doctorId, int duracion, LocalDate desdePedido, int diasPedidos, Instant ahora, ZoneId zona) {
        LocalDate hoy = ahora.atZone(zona).toLocalDate();
        LocalDate limite = hoy.plusDays(DIAS_MAXIMOS);
        LocalDate desde = desdePedido == null || desdePedido.isBefore(hoy) ? hoy : desdePedido;
        int dias = Math.max(1, Math.min(diasPedidos, 31));
        LocalDate hasta = desde.plusDays(dias).isAfter(limite) ? limite : desde.plusDays(dias);
        if (!desde.isBefore(hasta)) {
            return List.of();
        }
        List<HorarioAtencion> horario = horarioRepository.findByDoctorIdOrderByDiaSemanaAscHoraInicioAsc(doctorId);
        if (horario.isEmpty()) {
            return List.of();
        }
        Instant inicioRango = desde.atStartOfDay(zona).toInstant();
        Instant finRango = hasta.atStartOfDay(zona).toInstant();
        List<Cita> citas = citaRepository.findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(
                doctorId, EstadoCita.CANCELADA, inicioRango.minus(6, ChronoUnit.HOURS), finRango).stream()
                .filter(c -> !Cita.ORIGEN_SIN_CITA.equals(c.getOrigen()))
                .toList();
        List<BloqueoAgenda> bloqueos = bloqueoRepository.cruzados(doctorId, inicioRango, finRango);
        Instant minimo = ahora.plus(MINUTOS_ANTICIPACION, ChronoUnit.MINUTES);

        List<DiaDisponible> resultado = new ArrayList<>();
        for (LocalDate dia = desde; dia.isBefore(hasta); dia = dia.plusDays(1)) {
            int diaSemana = dia.getDayOfWeek().getValue();
            List<Instant> horas = new ArrayList<>();
            for (HorarioAtencion franja : horario) {
                if (franja.getDiaSemana() != diaSemana) {
                    continue;
                }
                for (LocalTime t = franja.getHoraInicio();
                     !t.plusMinutes(duracion).isAfter(franja.getHoraFin()) && !t.plusMinutes(duracion).isBefore(t);
                     t = t.plusMinutes(duracion)) {
                    ZonedDateTime inicioLocal = dia.atTime(t).atZone(zona);
                    Instant inicio = inicioLocal.toInstant();
                    Instant fin = inicio.plus(duracion, ChronoUnit.MINUTES);
                    if (inicio.isBefore(minimo) || cruza(inicio, fin, citas, bloqueos)) {
                        continue;
                    }
                    horas.add(inicio);
                }
            }
            if (!horas.isEmpty()) {
                horas.sort(null);
                resultado.add(new DiaDisponible(dia, horas));
            }
        }
        return resultado;
    }

    private static boolean cruza(Instant inicio, Instant fin, List<Cita> citas, List<BloqueoAgenda> bloqueos) {
        for (Cita c : citas) {
            Instant cInicio = c.getFechaHora();
            Instant cFin = cInicio.plus(c.getDuracionMinutos(), ChronoUnit.MINUTES);
            if (inicio.isBefore(cFin) && cInicio.isBefore(fin)) {
                return true;
            }
        }
        for (BloqueoAgenda b : bloqueos) {
            if (inicio.isBefore(b.getHasta()) && b.getDesde().isBefore(fin)) {
                return true;
            }
        }
        return false;
    }

    static String soloDigitos(String telefono) {
        return telefono == null ? "" : telefono.replaceAll("[^0-9]", "");
    }

    public ReservaHecha reservar(String slug, Reserva pedido) {
        if (pedido.sitioWeb() != null && !pedido.sitioWeb().isBlank()) {
            // campo trampa: solo un robot lo llena
            throw new BadRequestException("No se pudo agendar la cita.");
        }
        String nombre = pedido.nombre().trim().replaceAll("\\s+", " ");
        String email = pedido.email().trim().toLowerCase(Locale.ROOT);
        String digitos = soloDigitos(pedido.telefono());
        if (digitos.length() < 8 || digitos.length() > 15) {
            throw new BadRequestException("Revise su número de WhatsApp: debe tener al menos 8 dígitos.");
        }
        UUID tenantId = clinicaPublica(slug);
        Cita cita = comoClinica(tenantId, () -> {
            Tenant t = tenantRepository.findById(tenantId).orElseThrow(AgendaEnLineaService::noDisponible);
            Usuario medico = medicoPublico(tenantId, pedido.doctorId());
            int duracion = t.getAgendaDuracionMinutos();
            LocalDate dia = pedido.fechaHora().atZone(t.zona()).toLocalDate();
            boolean libre = calcular(medico.getId(), duracion, dia, 1, Instant.now(), t.zona()).stream()
                    .anyMatch(d -> d.horas().contains(pedido.fechaHora()));
            if (!libre) {
                throw new ConflictException("Esa hora acaba de ocuparse. Elija otra, por favor.");
            }
            if (citaRepository.contarEnLineaPendientes(email, digitos) >= PENDIENTES_MAXIMAS) {
                throw new ConflictException("Ya tiene " + PENDIENTES_MAXIMAS + " citas pendientes en esta clínica. "
                        + "Para agendar otra, comuníquese con la clínica.");
            }
            Paciente paciente = pacienteRepository.buscarParaAgendaEnLinea(nombre, email, digitos).orElse(null);
            if (paciente == null) {
                limitesPlanService.verificarCupoPaciente();
                paciente = pacienteRepository.save(Paciente.builder()
                        .tenant(t).nombre(nombre).telefono(pedido.telefono().trim()).email(email).build());
            } else {
                if (paciente.getEmail() == null || paciente.getEmail().isBlank()) {
                    paciente.setEmail(email);
                }
                if (paciente.getTelefono() == null || paciente.getTelefono().isBlank()) {
                    paciente.setTelefono(pedido.telefono().trim());
                }
            }
            String motivo = pedido.motivo() == null || pedido.motivo().isBlank() ? null : pedido.motivo().trim();
            Cita nueva = Cita.builder()
                    .tenant(t)
                    .paciente(paciente)
                    .doctor(medico)
                    .fechaHora(pedido.fechaHora())
                    .duracionMinutos(duracion)
                    .motivo(motivo)
                    .origen(Cita.ORIGEN_EN_LINEA)
                    .build();
            // agendada para hoy: el correo de agendada ya trae el boton de confirmar
            LocalDate hoy = LocalDate.now(t.zona());
            if (dia.equals(hoy)) {
                nueva.setConfirmacionEnviadaEn(Instant.now());
            }
            nueva = citaRepository.save(nueva);
            // nombres listos antes de cerrar la transaccion (los correos van despues)
            nueva.getTenant().getNombre();
            nueva.getDoctor().getNombre();
            return nueva;
        });

        avisarAgendada(cita, tenantId);
        Tenant t = cita.getTenant();
        return new ReservaHecha(cita.getTokenPaciente(), cita.getFechaHora(), cita.getDuracionMinutos(),
                cita.getDoctor().getNombre(), t.getNombre(), t.getDireccion(), t.getTelefono(), email);
    }

    private void avisarAgendada(Cita cita, UUID tenantId) {
        Tenant t = cita.getTenant();
        Paciente p = cita.getPaciente();
        Usuario medico = cita.getDoctor();
        String cuando = CorreoCita.dia(cita.getFechaHora(), cita.getTenant().zona()) + ", " + CorreoCita.hora(cita.getFechaHora(), cita.getTenant().zona());
        try {
            String filas = CorreoCita.fila("Fecha", CorreoCita.dia(cita.getFechaHora(), cita.getTenant().zona()))
                    + CorreoCita.fila("Hora", CorreoCita.hora(cita.getFechaHora(), cita.getTenant().zona()))
                    + CorreoCita.fila("Con", medico.getNombre())
                    + CorreoCita.fila("Dirección", t.getDireccion())
                    + CorreoCita.fila("Teléfono", t.getTelefono());
            emailSender.enviar(p.getEmail(), "Su cita quedó agendada · " + t.getNombre(), CorreoCita.armar(t.getNombre(),
                    "Hola " + primerNombre(p.getNombre()) + ",",
                    "Su cita quedó agendada. Estos son los datos:",
                    filas,
                    CorreoCita.boton("Ver, confirmar o cancelar mi cita", enlacePaciente(cita)),
                    "La mañana de su cita le escribiremos a este correo para que nos confirme su asistencia. "
                            + "Si no puede asistir, cancele desde el botón: así otro paciente puede usar ese espacio."));
        } catch (RuntimeException ex) {
            log.warn("No se pudo enviar el correo de cita agendada {}: {}", cita.getId(), ex.getMessage());
        }
        try {
            String filas = CorreoCita.fila("Paciente", p.getNombre())
                    + CorreoCita.fila("Cuándo", cuando)
                    + CorreoCita.fila("WhatsApp", p.getTelefono())
                    + CorreoCita.fila("Correo", p.getEmail())
                    + CorreoCita.fila("Motivo", cita.getMotivo());
            emailSender.enviar(medico.getEmail(), "Nueva cita en línea: " + p.getNombre() + " · " + cuando, CorreoCita.armar(t.getNombre(),
                    "Hola " + medico.getNombre() + ",",
                    "Un paciente se agendó desde su agenda en línea:",
                    filas,
                    CorreoCita.boton("Abrir la agenda", frontendUrl + "/agenda"),
                    "El día de la cita le pediremos al paciente que confirme por correo. En la agenda verá si confirmó."));
        } catch (RuntimeException ex) {
            log.warn("No se pudo enviar el aviso de cita en linea al medico {}: {}", medico.getId(), ex.getMessage());
        }
        PushService.Mensaje aviso = new PushService.Mensaje("Nueva cita en línea: " + p.getNombre(),
                cuando + (cita.getMotivo() != null ? " · " + cita.getMotivo() : ""), "/agenda", "en-linea-" + cita.getId());
        avisarEquipo(tenantId, medico.getId(), aviso);
    }

    /** Push al medico de la cita y a quienes llevan la agenda (administracion y recepcion). */
    private void avisarEquipo(UUID tenantId, UUID medicoId, PushService.Mensaje mensaje) {
        try {
            List<UUID> destinos = new ArrayList<>(List.of(medicoId));
            comoSistema(() -> {
                for (Rol rol : List.of(Rol.ADMIN_CLINICA, Rol.RECEPCIONISTA)) {
                    usuarioRepository.findByTenant_IdAndRolAndActivoTrue(tenantId, rol).forEach(u -> {
                        if (!destinos.contains(u.getId())) {
                            destinos.add(u.getId());
                        }
                    });
                }
                return null;
            });
            TenantContext.set(null, true);
            try {
                destinos.forEach(id -> pushService.enviarAUsuario(id, mensaje));
            } finally {
                TenantContext.clear();
            }
        } catch (RuntimeException ex) {
            log.warn("No se pudo enviar el aviso push: {}", ex.getMessage());
        }
    }

    static String primerNombre(String nombre) {
        return nombre == null ? "" : nombre.trim().split("\\s+")[0];
    }

    // --------------------------------------------------- enlace del paciente

    private static boolean puedeResponder(Cita c, Instant ahora) {
        return (c.getEstado() == EstadoCita.PROGRAMADA || c.getEstado() == EstadoCita.CONFIRMADA)
                && c.getFechaHora().isAfter(ahora);
    }

    private static CitaDelPaciente vista(Cita c) {
        Tenant t = c.getTenant();
        return new CitaDelPaciente(primerNombre(c.getPaciente().getNombre()), t.getNombre(), t.getLogoImagen(), t.getDireccion(),
                t.getTelefono(), c.getDoctor().getNombre(), c.getFechaHora(), c.getDuracionMinutos(), c.getEstado().name(),
                puedeResponder(c, Instant.now()), c.getConfirmadaPorPacienteEn(), t.getZonaHoraria());
    }

    private static NotFoundException citaNoEncontrada() {
        return new NotFoundException("No encontramos esta cita. Revise el enlace o comuníquese con la clínica.");
    }

    public CitaDelPaciente citaDelPaciente(String token) {
        return comoSistema(() -> vista(citaRepository.findByTokenPaciente(token).orElseThrow(AgendaEnLineaService::citaNoEncontrada)));
    }

    public CitaDelPaciente confirmar(String token) {
        Cita cita = comoSistema(() -> {
            Cita c = citaRepository.findByTokenPaciente(token).orElseThrow(AgendaEnLineaService::citaNoEncontrada);
            if (!puedeResponder(c, Instant.now())) {
                throw new ConflictException("Esta cita ya no se puede confirmar.");
            }
            boolean primeraVez = c.getConfirmadaPorPacienteEn() == null;
            c.setEstado(EstadoCita.CONFIRMADA);
            if (primeraVez) {
                c.setConfirmadaPorPacienteEn(Instant.now());
            }
            return citaRepository.save(c);
        });
        avisarEquipo(cita.getTenant().getId(), cita.getDoctor().getId(), new PushService.Mensaje(
                cita.getPaciente().getNombre() + " confirmó su cita",
                CorreoCita.dia(cita.getFechaHora(), cita.getTenant().zona()) + ", " + CorreoCita.hora(cita.getFechaHora(), cita.getTenant().zona()),
                "/agenda", "confirmada-" + cita.getId()));
        return comoSistema(() -> vista(citaRepository.findByTokenPaciente(token).orElseThrow(AgendaEnLineaService::citaNoEncontrada)));
    }

    public CitaDelPaciente cancelar(String token) {
        Cita cita = comoSistema(() -> {
            Cita c = citaRepository.findByTokenPaciente(token).orElseThrow(AgendaEnLineaService::citaNoEncontrada);
            if (!puedeResponder(c, Instant.now())) {
                throw new ConflictException("Esta cita ya no se puede cancelar desde aquí. Comuníquese con la clínica.");
            }
            c.setEstado(EstadoCita.CANCELADA);
            c.setCanceladaPorPacienteEn(Instant.now());
            return citaRepository.save(c);
        });
        avisarEquipo(cita.getTenant().getId(), cita.getDoctor().getId(), new PushService.Mensaje(
                cita.getPaciente().getNombre() + " canceló su cita",
                "Quedó libre: " + CorreoCita.dia(cita.getFechaHora(), cita.getTenant().zona()) + ", " + CorreoCita.hora(cita.getFechaHora(), cita.getTenant().zona()),
                "/agenda", "cancelada-" + cita.getId()));
        return comoSistema(() -> vista(citaRepository.findByTokenPaciente(token).orElseThrow(AgendaEnLineaService::citaNoEncontrada)));
    }

    // ------------------------------------------- confirmaciones de la manana

    /**
     * Desde las 7:00 a. m. (hora de cada clinica): a cada paciente con cita hoy
     * y correo registrado le llega "¿Nos confirma su cita de hoy?". Lo llama el
     * job como sistema; cada cita se marca para no escribirle dos veces.
     */
    public int enviarConfirmacionesDelDia(Instant ahora) {
        List<Cita> citas = comoSistema(() -> {
            // cada clinica en su hora: desde las 7:00 de su manana, solo las citas de su "hoy"
            List<Cita> lista = citaRepository.findParaConfirmar(ahora, ahora.plus(30, ChronoUnit.HOURS)).stream()
                    .filter(c -> {
                        ZonedDateTime local = ahora.atZone(c.getTenant().zona());
                        return !local.toLocalTime().isBefore(HORA_CONFIRMACIONES)
                                && c.getFechaHora().atZone(c.getTenant().zona()).toLocalDate().equals(local.toLocalDate());
                    })
                    .toList();
            lista.forEach(c -> c.setConfirmacionEnviadaEn(ahora));
            citaRepository.saveAll(lista);
            return lista;
        });
        int enviados = 0;
        for (Cita c : citas) {
            Tenant t = c.getTenant();
            try {
                String filas = CorreoCita.fila("Hoy a las", CorreoCita.hora(c.getFechaHora(), t.zona()))
                        + CorreoCita.fila("Con", c.getDoctor().getNombre())
                        + CorreoCita.fila("Dirección", t.getDireccion());
                emailSender.enviar(c.getPaciente().getEmail(), "¿Nos confirma su cita de hoy? · " + t.getNombre(), CorreoCita.armar(t.getNombre(),
                        "Buenos días, " + primerNombre(c.getPaciente().getNombre()) + ".",
                        "Hoy tiene cita con nosotros. ¿Nos confirma que asistirá? Es un solo toque.",
                        filas,
                        CorreoCita.boton("Confirmar o cancelar", enlacePaciente(c)),
                        "Si no puede venir, cancele desde el mismo botón: así le damos ese espacio a otro paciente."));
                enviados++;
            } catch (RuntimeException ex) {
                log.warn("No se pudo enviar la confirmacion de la cita {}: {}", c.getId(), ex.getMessage());
            }
        }
        return enviados;
    }
}
