package com.goram.clinic.consulta;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import com.goram.clinic.usuario.Rol;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConsultaService {

    // sin 0/O ni 1/I/L: el codigo se puede dictar o teclear desde el papel
    private static final char[] ALFABETO_CODIGO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ConsultaRepository consultaRepository;
    private final CitaRepository citaRepository;
    private final TenantRepository tenantRepository;

    // Las notas clinicas son datos de salud: la recepcion agenda y cobra, pero
    // no lee ni escribe expedientes (CLAUDE.md seccion 8).
    public static void exigirAccesoClinico(String rol) {
        if (Rol.RECEPCIONISTA.name().equals(rol)) {
            throw new ForbiddenException("La recepción no tiene acceso a las notas clínicas");
        }
    }

    @Transactional
    public ConsultaResponse actualizar(UUID id, ConsultaRequest request) {
        Consulta consulta = consultaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Consulta no encontrada: " + id));
        aplicar(consulta, request);
        consulta.setActualizadoEn(Instant.now());
        return ConsultaResponse.from(consultaRepository.save(consulta));
    }

    @Transactional
    public ConsultaResponse crear(ConsultaRequest request) {
        Cita cita = citaRepository.findById(request.citaId())
                .orElseThrow(() -> new NotFoundException("Cita no encontrada: " + request.citaId()));

        if (consultaRepository.existsByCitaId(cita.getId())) {
            throw new ConflictException("Ya existe una consulta registrada para esta cita");
        }

        Consulta consulta = Consulta.builder()
                .tenant(tenantRepository.getReferenceById(TenantContext.getTenantId()))
                .cita(cita)
                .codigoVerificacion(nuevoCodigoVerificacion())
                .build();
        aplicar(consulta, request);

        // registrar la consulta es atender la cita
        if (cita.getEstado() != EstadoCita.CANCELADA) {
            cita.setEstado(EstadoCita.COMPLETADA);
            citaRepository.save(cita);
        }

        return ConsultaResponse.from(consultaRepository.save(consulta));
    }

    @Transactional(readOnly = true)
    public ConsultaResponse obtener(UUID id) {
        return consultaRepository.findById(id)
                .map(ConsultaResponse::from)
                .orElseThrow(() -> new NotFoundException("Consulta no encontrada: " + id));
    }

    @Transactional(readOnly = true)
    public ConsultaResponse obtenerPorCita(UUID citaId) {
        return consultaRepository.findByCitaId(citaId)
                .map(ConsultaResponse::from)
                .orElseThrow(() -> new NotFoundException("No hay consulta registrada para la cita: " + citaId));
    }

    @Transactional(readOnly = true)
    public List<ConsultaResponse> listar() {
        return consultaRepository.findAllByOrderByCitaFechaHoraDesc().stream()
                .map(ConsultaResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ConsultaResponse> listarPorPaciente(UUID pacienteId) {
        return consultaRepository.findByCitaPacienteIdOrderByCitaFechaHoraDesc(pacienteId).stream()
                .map(ConsultaResponse::from)
                .toList();
    }

    // Los medicamentos que esta clinica receta, del mas usado al menos usado,
    // con la ultima forma en que se indicaron: autocompleta la receta.
    @Transactional(readOnly = true)
    public List<RecetaItem> medicamentosFrecuentes() {
        return consultaRepository.medicamentosFrecuentes().stream()
                .map(f -> new RecetaItem(f.getMedicamento(), f.getDosis(), f.getFrecuencia(), f.getDuracion(), f.getIndicaciones()))
                .toList();
    }

    // Llamado sin tenant (pagina publica): el controlador abre el contexto de
    // super admin antes de la transaccion para que RLS deje encontrar el codigo.
    @Transactional(readOnly = true)
    public VerificacionRecetaResponse verificar(String codigo) {
        Consulta consulta = consultaRepository.findByCodigoVerificacion(codigo.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("No existe un documento con ese código"));
        Cita cita = consulta.getCita();
        return new VerificacionRecetaResponse(
                consulta.getCodigoVerificacion(),
                consulta.getCreadoEn(),
                consulta.getTenant().getNombre(),
                cita.getDoctor().getNombre(),
                cita.getDoctor().getEspecialidad(),
                cita.getDoctor().getJvpm(),
                iniciales(cita.getPaciente().getNombre()),
                consulta.getRecetaItems(),
                consulta.getTenant().getPais().name());
    }

    private void aplicar(Consulta consulta, ConsultaRequest r) {
        consulta.setMotivoConsulta(texto(r.motivoConsulta()));
        consulta.setNotas(texto(r.notas()));
        consulta.setExamenFisico(texto(r.examenFisico()));
        consulta.setPresionSistolica(r.presionSistolica());
        consulta.setPresionDiastolica(r.presionDiastolica());
        consulta.setFrecuenciaCardiaca(r.frecuenciaCardiaca());
        consulta.setFrecuenciaRespiratoria(r.frecuenciaRespiratoria());
        consulta.setTemperatura(r.temperatura());
        consulta.setSaturacionO2(r.saturacionO2());
        consulta.setPesoKg(r.pesoKg());
        consulta.setTallaCm(r.tallaCm());
        consulta.setGlucosaMgDl(r.glucosaMgDl());
        consulta.setDiagnosticos(r.diagnosticos() == null ? new ArrayList<>() : r.diagnosticos().stream()
                .map(d -> new DiagnosticoItem(texto(d.codigo()), d.descripcion().trim()))
                .collect(Collectors.toCollection(ArrayList::new)));
        consulta.setDiagnostico(texto(r.diagnostico()));
        consulta.setRecetaItems(r.recetaItems() == null ? new ArrayList<>() : r.recetaItems().stream()
                .map(i -> new RecetaItem(i.medicamento().trim(), texto(i.dosis()), texto(i.frecuencia()),
                        texto(i.duracion()), texto(i.indicaciones())))
                .collect(Collectors.toCollection(ArrayList::new)));
        consulta.setReceta(texto(r.receta()));
        consulta.setIndicaciones(texto(r.indicaciones()));
        consulta.setProximoControl(r.proximoControl());
    }

    public static String nuevoCodigoVerificacion() {
        char[] codigo = new char[10];
        for (int i = 0; i < codigo.length; i++) {
            codigo[i] = ALFABETO_CODIGO[RANDOM.nextInt(ALFABETO_CODIGO.length)];
        }
        return new String(codigo);
    }

    // "María José López" -> "M. J. L." : la farmacia confirma el documento sin
    // ver el nombre completo del paciente.
    static String iniciales(String nombre) {
        return Arrays.stream(nombre.trim().split("\\s+"))
                .filter(p -> !p.isEmpty())
                .map(p -> p.substring(0, 1).toUpperCase() + ".")
                .collect(Collectors.joining(" "));
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
