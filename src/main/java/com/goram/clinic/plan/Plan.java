package com.goram.clinic.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "planes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String codigo;

    @Column(nullable = false)
    private String nombre;

    @Column(name = "precio_mensual", nullable = false)
    private BigDecimal precioMensual;

    @Column(name = "incluye_facturacion_electronica", nullable = false)
    @Builder.Default
    private boolean incluyeFacturacionElectronica = false;

    // V31: los pacientes se agendan solos desde un enlace publico
    @Column(name = "incluye_agenda_en_linea", nullable = false)
    @Builder.Default
    private boolean incluyeAgendaEnLinea = false;

    @Column(name = "limite_usuarios")
    private Integer limiteUsuarios;

    @Column(name = "limite_pacientes")
    private Integer limitePacientes;

    // Usuarios activos que atienden pacientes (DOCTOR o admin-medico). NULL = sin limite.
    @Column(name = "limite_doctores")
    private Integer limiteDoctores;

    @Column(nullable = false)
    @Builder.Default
    private boolean activo = true;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
