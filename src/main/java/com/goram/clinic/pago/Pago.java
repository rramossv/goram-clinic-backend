package com.goram.clinic.pago;

import com.goram.clinic.suscripcion.Suscripcion;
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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pagos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "suscripcion_id", nullable = false)
    private Suscripcion suscripcion;

    // lo cobrado a la tarjeta; cubiertoBilletera es lo que salio del saldo de referidos
    @Column(nullable = false)
    private BigDecimal monto;

    @Column(name = "cubierto_billetera", nullable = false)
    @Builder.Default
    private BigDecimal cubiertoBilletera = BigDecimal.ZERO;

    @Column(nullable = false)
    private String metodo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoPago estado;

    @Column(name = "referencia_pasarela")
    private String referenciaPasarela;

    // enlace de pago de Wompi (solo pagos PENDIENTE/confirmados por Wompi)
    @Column(name = "enlace_id")
    private String enlaceId;

    @Column(name = "enlace_url")
    private String enlaceUrl;

    @Column(name = "confirmado_en")
    private Instant confirmadoEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
