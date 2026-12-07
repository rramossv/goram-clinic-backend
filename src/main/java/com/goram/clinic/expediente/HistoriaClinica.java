package com.goram.clinic.expediente;

import com.goram.clinic.tenant.Tenant;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

/** Historia clinica del paciente (NOM-004, numeral 6.1). Una por paciente. */
@Entity
@Table(name = "historias_clinicas")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HistoriaClinica {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @Column(name = "paciente_id", nullable = false, unique = true, updatable = false)
    private UUID pacienteId;

    @Column(columnDefinition = "TEXT") private String heredofamiliares;
    @Column(name = "personales_patologicos", columnDefinition = "TEXT") private String personalesPatologicos;
    @Column(name = "personales_no_patologicos", columnDefinition = "TEXT") private String personalesNoPatologicos;
    @Column(name = "gineco_obstetricos", columnDefinition = "TEXT") private String ginecoObstetricos;
    @Column(name = "padecimiento_actual", columnDefinition = "TEXT") private String padecimientoActual;
    @Column(name = "interrogatorio_sistemas", columnDefinition = "TEXT") private String interrogatorioSistemas;
    @Column(name = "exploracion_fisica", columnDefinition = "TEXT") private String exploracionFisica;
    @Column(name = "estudios_previos", columnDefinition = "TEXT") private String estudiosPrevios;
    @Column(columnDefinition = "TEXT") private String diagnosticos;
    @Column(name = "plan_tratamiento", columnDefinition = "TEXT") private String planTratamiento;
    @Column(columnDefinition = "TEXT") private String pronostico;

    @Column(name = "actualizada_en", nullable = false)
    @Builder.Default
    private Instant actualizadaEn = Instant.now();

    @Column(name = "actualizada_por")
    private UUID actualizadaPor;
}
