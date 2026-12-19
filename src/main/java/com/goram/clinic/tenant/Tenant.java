package com.goram.clinic.tenant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
@Table(name = "tenants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Tenant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false, unique = true)
    private String nit;

    private String nrc;

    private String giro;

    private String telefono;

    private String direccion;

    @Column(name = "logo_imagen", columnDefinition = "TEXT")
    private String logoImagen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EstadoTenant estado = EstadoTenant.ACTIVO;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_practica", nullable = false)
    @Builder.Default
    private TipoPractica tipoPractica = TipoPractica.CLINICA;

    @Enumerated(EnumType.STRING)
    @Column(name = "modo_iva", nullable = false)
    @Builder.Default
    private ModoIva modoIva = ModoIva.INCLUIDO;

    // programa de referidos (V25): su enlace de invitacion, quien la invito y
    // cuanto gana por cada clinica invitada que paga
    @Column(name = "codigo_referido", nullable = false, unique = true, updatable = false)
    private String codigoReferido;

    @Column(name = "referido_por", updatable = false)
    private UUID referidoPor;

    @Column(name = "premio_referido", nullable = false)
    @Builder.Default
    private BigDecimal premioReferido = new BigDecimal("3.00");

    // V26: mensualidad pactada con esta clinica; null = precio del plan
    @Column(name = "precio_especial")
    private BigDecimal precioEspecial;

    // V31: agenda en linea (planes Clinica y Clinica Plus). El slug arma el
    // enlace publico clinic.goramsv.com/agendar/{slug}.
    @Column(name = "agenda_slug", unique = true)
    private String agendaSlug;

    @Column(name = "agenda_activa", nullable = false)
    @Builder.Default
    private boolean agendaActiva = false;

    @Column(name = "agenda_duracion_minutos", nullable = false)
    @Builder.Default
    private short agendaDuracionMinutos = 30;

    // V32: pais de la clinica (SV, GT, HN); solo cambia etiquetas y formatos
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Pais pais = Pais.SV;

    // V33: hora local de la clinica (horarios, agenda en linea, correos)
    @Column(name = "zona_horaria", nullable = false)
    @Builder.Default
    private String zonaHoraria = Pais.SV.zonaPorDefecto();

    public java.time.ZoneId zona() {
        return Pais.zona(zonaHoraria);
    }

    // V39: atribucion de anuncios (cookies _fbp/_fbc, IP y navegador al registrarse; utm_*)
    @Column(name = "meta_fbp")
    private String metaFbp;

    @Column(name = "meta_fbc")
    private String metaFbc;

    @Column(name = "meta_ip")
    private String metaIp;

    @Column(name = "meta_user_agent")
    private String metaUserAgent;

    @Column(name = "origen_campana")
    private String origenCampana;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
