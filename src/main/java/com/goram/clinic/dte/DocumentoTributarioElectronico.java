package com.goram.clinic.dte;

import com.goram.clinic.factura.Factura;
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
@Table(name = "documentos_dte")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentoTributarioElectronico {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "factura_id", nullable = false, unique = true)
    private Factura factura;

    @Column(name = "codigo_generacion", nullable = false)
    private String codigoGeneracion;

    @Column(name = "numero_control", nullable = false)
    private String numeroControl;

    @Column(name = "sello_recepcion")
    private String selloRecepcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EstadoDte estado = EstadoDte.PENDIENTE;

    // "00" = pruebas, "01" = produccion (ver CLAUDE.md seccion 6). Fijo en
    // "00" mientras el emisor sea simulado.
    @Column(nullable = false)
    @Builder.Default
    private String ambiente = "00";

    @Column(name = "json_enviado", columnDefinition = "TEXT")
    private String jsonEnviado;

    @Column(name = "json_respuesta", columnDefinition = "TEXT")
    private String jsonRespuesta;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
