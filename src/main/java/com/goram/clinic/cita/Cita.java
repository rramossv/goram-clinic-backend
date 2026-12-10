package com.goram.clinic.cita;

import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "citas")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Cita {

    public static final String ORIGEN_CLINICA = "CLINICA";
    public static final String ORIGEN_EN_LINEA = "EN_LINEA";
    // V37: llego sin cita, por orden de llegada
    public static final String ORIGEN_SIN_CITA = "SIN_CITA";
    private static final java.security.SecureRandom AZAR = new java.security.SecureRandom();

    public static String nuevoToken() {
        byte[] bytes = new byte[24];
        AZAR.nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paciente_id", nullable = false)
    private Paciente paciente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Usuario doctor;

    @Column(name = "fecha_hora", nullable = false)
    private Instant fechaHora;

    @Column(name = "duracion_minutos", nullable = false)
    @Builder.Default
    private int duracionMinutos = 30;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EstadoCita estado = EstadoCita.PROGRAMADA;

    private String motivo;

    @Column(name = "llegada_en")
    private Instant llegadaEn;

    @Column(name = "atencion_inicio_en")
    private Instant atencionInicioEn;

    @Column(name = "aviso_push_enviado_en")
    private Instant avisoPushEnviadoEn;

    @Column(name = "recordatorio_enviado_en")
    private Instant recordatorioEnviadoEn;

    // V31: CLINICA (la agendo el personal) o EN_LINEA (el paciente, desde el enlace publico)
    @Column(nullable = false, updatable = false)
    @Builder.Default
    private String origen = ORIGEN_CLINICA;

    // Enlace secreto del paciente: /cita/{token} para confirmar o cancelar sin cuenta.
    @Column(name = "token_paciente", nullable = false, unique = true, updatable = false)
    @Builder.Default
    private String tokenPaciente = nuevoToken();

    @Column(name = "confirmacion_enviada_en")
    private Instant confirmacionEnviadaEn;

    @Column(name = "confirmada_por_paciente_en")
    private Instant confirmadaPorPacienteEn;

    @Column(name = "cancelada_por_paciente_en")
    private Instant canceladaPorPacienteEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
