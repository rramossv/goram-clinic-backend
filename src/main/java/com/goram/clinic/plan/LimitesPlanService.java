package com.goram.clinic.plan;

import com.goram.clinic.common.ConflictException;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.suscripcion.Suscripcion;
import com.goram.clinic.suscripcion.SuscripcionRepository;
import com.goram.clinic.tenancy.TenantContext;
import com.goram.clinic.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// Hace cumplir limite_usuarios / limite_pacientes del plan contratado. Solo
// cuenta registros ACTIVOS: desactivar a alguien libera su cupo. Los conteos
// no filtran por tenant en Java -- RLS ya los limita a la clinica actual.
// Una clinica que ya excede su limite no pierde nada; solo no puede agregar mas.
@Service
@RequiredArgsConstructor
public class LimitesPlanService {

    private final SuscripcionRepository suscripcionRepository;
    private final UsuarioRepository usuarioRepository;
    private final PacienteRepository pacienteRepository;

    public void verificarCupoUsuario() {
        Plan plan = planActual();
        if (plan != null && plan.getLimiteUsuarios() != null
                && usuarioRepository.countByActivoTrue() >= plan.getLimiteUsuarios()) {
            throw new ConflictException("Su plan " + plan.getNombre() + " permite hasta "
                    + plan.getLimiteUsuarios() + " usuarios activos. Mejore su plan para agregar más.");
        }
    }

    public void verificarCupoDoctor() {
        Plan plan = planActual();
        if (plan != null && plan.getLimiteDoctores() != null
                && usuarioRepository.countByActivoTrueAndAtiendePacientesTrue() >= plan.getLimiteDoctores()) {
            String cupo = plan.getLimiteDoctores() == 1 ? "1 médico" : plan.getLimiteDoctores() + " médicos";
            throw new ConflictException("Su plan " + plan.getNombre() + " permite " + cupo
                    + ". Mejore su plan para agregar más.");
        }
    }

    public void verificarCupoPaciente() {
        Plan plan = planActual();
        if (plan != null && plan.getLimitePacientes() != null
                && pacienteRepository.countByActivoTrue() >= plan.getLimitePacientes()) {
            throw new ConflictException("Su plan " + plan.getNombre() + " permite hasta "
                    + plan.getLimitePacientes() + " pacientes activos. Mejore su plan para agregar más.");
        }
    }

    private Plan planActual() {
        return suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .map(Suscripcion::getPlan)
                .orElse(null);
    }
}
