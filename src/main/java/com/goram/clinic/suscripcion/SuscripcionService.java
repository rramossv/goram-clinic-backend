package com.goram.clinic.suscripcion;

import com.goram.clinic.common.BadRequestException;
import com.goram.clinic.common.ConflictException;
import com.goram.clinic.common.ForbiddenException;
import com.goram.clinic.paciente.PacienteRepository;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.plan.PlanRepository;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.UsuarioRepository;
import com.goram.clinic.common.NotFoundException;
import com.goram.clinic.pago.EstadoPago;
import com.goram.clinic.pago.Pago;
import com.goram.clinic.pago.PagoRepository;
import com.goram.clinic.pago.PagoResponse;
import com.goram.clinic.pago.ProcesadorPago;
import com.goram.clinic.pago.ResultadoCobro;
import com.goram.clinic.tenancy.TenantContext;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SuscripcionService {

    private static final int DIAS_CICLO_FACTURACION = 30;

    private final SuscripcionRepository suscripcionRepository;
    private final PagoRepository pagoRepository;
    private final ProcesadorPago procesadorPago;
    private final PlanRepository planRepository;
    private final UsuarioRepository usuarioRepository;
    private final PacienteRepository pacienteRepository;
    private final AccesoSuscripcion acceso;

    // El cambio aplica de inmediato; el nuevo precio se cobra en la proxima
    // renovacion. Bajar de plan exige que lo que ya existe quepa en el nuevo.
    @Transactional
    public SuscripcionResponse cambiarPlan(String planCodigo, String rolSolicitante) {
        if (!Rol.ADMIN_CLINICA.name().equals(rolSolicitante)) {
            throw new ForbiddenException("Solo un administrador puede cambiar el plan");
        }
        Suscripcion suscripcion = suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .orElseThrow(() -> new NotFoundException("No hay suscripción para esta clínica"));
        Plan nuevo = planRepository.findByCodigo(planCodigo)
                .filter(Plan::isActivo)
                .orElseThrow(() -> new BadRequestException("Plan no válido: " + planCodigo));
        if (nuevo.getId().equals(suscripcion.getPlan().getId())) {
            throw new ConflictException("Ya estas en el plan " + nuevo.getNombre());
        }

        long usuarios = usuarioRepository.countByActivoTrue();
        long medicos = usuarioRepository.countByActivoTrueAndAtiendePacientesTrue();
        long pacientes = pacienteRepository.countByActivoTrue();
        if (nuevo.getLimiteUsuarios() != null && usuarios > nuevo.getLimiteUsuarios()) {
            throw new ConflictException("El plan " + nuevo.getNombre() + " permite " + nuevo.getLimiteUsuarios()
                    + " usuarios y tenés " + usuarios + " activos. Desactivá usuarios antes de cambiar.");
        }
        if (nuevo.getLimiteDoctores() != null && medicos > nuevo.getLimiteDoctores()) {
            throw new ConflictException("El plan " + nuevo.getNombre() + " permite " + nuevo.getLimiteDoctores()
                    + " médicos y tenés " + medicos + " activos. Desactivá médicos antes de cambiar.");
        }
        if (nuevo.getLimitePacientes() != null && pacientes > nuevo.getLimitePacientes()) {
            throw new ConflictException("El plan " + nuevo.getNombre() + " permite " + nuevo.getLimitePacientes()
                    + " pacientes activos y tenes " + pacientes + ".");
        }

        suscripcion.setPlan(nuevo);
        Suscripcion guardada = suscripcionRepository.save(suscripcion);
        return SuscripcionResponse.from(guardada, acceso.requierePago(guardada));
    }

    @Transactional(readOnly = true)
    public SuscripcionResponse obtenerActual() {
        return suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .map(s -> SuscripcionResponse.from(s, acceso.requierePago(s)))
                .orElseThrow(() -> new NotFoundException("No hay suscripción para esta clínica"));
    }

    @Transactional
    public PagoResponse pagar() {
        Suscripcion suscripcion = suscripcionRepository.findByTenantId(TenantContext.getTenantId())
                .orElseThrow(() -> new NotFoundException("No hay suscripción para esta clínica"));

        if (suscripcion.getEstado() == EstadoSuscripcion.CANCELADA) {
            throw new ConflictException("La suscripción está cancelada");
        }

        ResultadoCobro resultado = procesadorPago.cobrar(
                suscripcion.getPlan().getPrecioMensual(),
                "Suscripcion GoRam Clinic - " + suscripcion.getPlan().getNombre());

        Pago pago = pagoRepository.save(Pago.builder()
                .tenant(suscripcion.getTenant())
                .suscripcion(suscripcion)
                .monto(suscripcion.getPlan().getPrecioMensual())
                .metodo(procesadorPago.nombre())
                .estado(resultado.exitoso() ? EstadoPago.EXITOSO : EstadoPago.FALLIDO)
                .referenciaPasarela(resultado.referencia())
                .build());

        if (resultado.exitoso()) {
            suscripcion.setEstado(EstadoSuscripcion.ACTIVA);
            suscripcion.setProximaFechaCobro(Instant.now().plus(DIAS_CICLO_FACTURACION, ChronoUnit.DAYS));
            suscripcionRepository.save(suscripcion);
            acceso.olvidar(suscripcion.getTenant().getId());
        }

        return PagoResponse.from(pago, resultado.exitoso() ? null : resultado.mensaje());
    }
}
