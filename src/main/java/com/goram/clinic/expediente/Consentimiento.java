package com.goram.clinic.expediente;

import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.usuario.Usuario;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

/** Carta de consentimiento informado (NOM-004, numeral 10.1). Inmutable. */
@Entity
@Table(name = "consentimientos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Consentimiento {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paciente_id", nullable = false, updatable = false)
    private Paciente paciente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "medico_id", nullable = false, updatable = false)
    private Usuario medico;

    @Column(nullable = false, updatable = false) private String titulo;
    @Column(nullable = false, updatable = false, columnDefinition = "TEXT") private String contenido;
    @Column(name = "firmante_nombre", nullable = false, updatable = false) private String firmanteNombre;
    @Column(name = "firmante_parentesco", updatable = false) private String firmanteParentesco;
    @Column(name = "firma_firmante", nullable = false, updatable = false, columnDefinition = "TEXT") private String firmaFirmante;
    @Column(name = "testigo1_nombre", updatable = false) private String testigo1Nombre;
    @Column(name = "testigo1_firma", updatable = false, columnDefinition = "TEXT") private String testigo1Firma;
    @Column(name = "testigo2_nombre", updatable = false) private String testigo2Nombre;
    @Column(name = "testigo2_firma", updatable = false, columnDefinition = "TEXT") private String testigo2Firma;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
