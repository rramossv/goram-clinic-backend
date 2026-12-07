package com.goram.clinic.paciente;

import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.plan.LimitesPlanService;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.tenant.TenantRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PacienteService {

    private final PacienteRepository pacienteRepository;
    private final TenantRepository tenantRepository;
    private final LimitesPlanService limitesPlanService;

    @Transactional
    public PacienteResponse crear(PacienteRequest request) {
        UUID tenantId = TenantContext.getTenantId();
        limitesPlanService.verificarCupoPaciente();

        Paciente paciente = Paciente.builder()
                .tenant(tenantRepository.getReferenceById(tenantId))
                .nombre(request.nombre())
                .documentoIdentidad(request.documentoIdentidad())
                .fechaNacimiento(request.fechaNacimiento())
                .sexo(request.sexo())
                .telefono(request.telefono())
                .email(request.email())
                .direccion(request.direccion())
                .alergias(request.alergias())
                .antecedentes(request.antecedentes())
                .tipoSangre(vacioANullTexto(request.tipoSangre()))
                .medicamentosActuales(request.medicamentosActuales())
                .tutorNombre(vacioANullTexto(request.tutorNombre()))
                .build();
        validarDocumento(paciente);

        return PacienteResponse.from(pacienteRepository.save(paciente));
    }

    @Transactional(readOnly = true)
    public List<PacienteResponse> listar() {
        return pacienteRepository.findAllByOrderByNombreAsc().stream()
                .map(PacienteResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PacienteResponse obtener(UUID id) {
        return pacienteRepository.findById(id)
                .map(PacienteResponse::from)
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + id));
    }

    @Transactional
    public PacienteResponse actualizar(UUID id, PacienteRequest request) {
        Paciente paciente = pacienteRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + id));

        paciente.setNombre(request.nombre());
        paciente.setDocumentoIdentidad(request.documentoIdentidad());
        paciente.setTutorNombre(vacioANullTexto(request.tutorNombre()));
        validarDocumento(paciente);
        paciente.setFechaNacimiento(request.fechaNacimiento());
        paciente.setSexo(request.sexo());
        paciente.setTelefono(request.telefono());
        paciente.setEmail(request.email());
        paciente.setDireccion(request.direccion());
        paciente.setAlergias(request.alergias());
        paciente.setAntecedentes(request.antecedentes());
        paciente.setTipoSangre(vacioANullTexto(request.tipoSangre()));
        paciente.setMedicamentosActuales(request.medicamentosActuales());

        return PacienteResponse.from(pacienteRepository.save(paciente));
    }

    @Transactional
    public PacienteResponse cambiarActivo(UUID id, boolean activo) {
        Paciente paciente = pacienteRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Paciente no encontrado: " + id));

        if (activo && !paciente.isActivo()) {
            limitesPlanService.verificarCupoPaciente();
        }
        paciente.setActivo(activo);

        return PacienteResponse.from(pacienteRepository.save(paciente));
    }

    private static String vacioANullTexto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static final java.util.regex.Pattern CURP = java.util.regex.Pattern.compile("^[A-Z]{4}\\d{6}[HMX][A-Z]{5}[A-Z0-9]\\d$");

    /** En Mexico el documento es la CURP: 18 caracteres con formato oficial. */
    private void validarDocumento(Paciente paciente) {
        String doc = paciente.getDocumentoIdentidad();
        if (doc == null || doc.isBlank()) {
            return;
        }
        com.goram.clinic.tenant.Tenant tenant = tenantRepository.findById(TenantContext.getTenantId()).orElse(null);
        if (tenant != null && tenant.getPais() == com.goram.clinic.tenant.Pais.MX) {
            String curp = doc.trim().toUpperCase(java.util.Locale.ROOT);
            if (!CURP.matcher(curp).matches()) {
                throw new com.goram.clinic.common.BadRequestException("La CURP debe tener 18 caracteres, por ejemplo LOPM900101MDFPRR09.");
            }
            paciente.setDocumentoIdentidad(curp);
        }
    }
}
