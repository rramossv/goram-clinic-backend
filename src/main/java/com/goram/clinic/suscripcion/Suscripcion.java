package com.goram.clinic.suscripcion;

import com.goram.clinic.plan.Plan;
import com.goram.clinic.tenant.Tenant;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "suscripciones")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Suscripcion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, unique = true)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EstadoSuscripcion estado = EstadoSuscripcion.PENDIENTE_PAGO;

    @Column(name = "fecha_inicio", nullable = false)
    @Builder.Default
    private Instant fechaInicio = Instant.now();

    @Column(name = "proxima_fecha_cobro", nullable = false)
    private Instant proximaFechaCobro;

    // cobro automatico (enlace recurrente de Wompi propio de esta clinica)
    @Column(name = "recurrente_id")
    private String recurrenteId;

    @Column(name = "recurrente_url")
    private String recurrenteUrl;

    @Column(name = "recurrente_monto")
    private java.math.BigDecimal recurrenteMonto;

    @Column(name = "recurrente_dia")
    private Integer recurrenteDia;

    @Column(name = "recurrente_afiliado_en")
    private Instant recurrenteAfiliadoEn;

    // prueba gratis de 7 dias (registro desde la campana): sin pagar hasta esta fecha
    @Column(name = "prueba_hasta")
    private Instant pruebaHasta;

    // ultimo dia de prueba (5 o 6) cuyo correo ya se envio
    @Column(name = "prueba_ultimo_aviso")
    private Integer pruebaUltimoAviso;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
