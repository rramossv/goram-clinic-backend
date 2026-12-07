package com.goram.clinic.consulta;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.tenant.Tenant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "consultas")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Consulta {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cita_id", nullable = false, unique = true)
    private Cita cita;

    @Column(name = "motivo_consulta", columnDefinition = "TEXT")
    private String motivoConsulta;

    // evolucion / historia de la enfermedad actual
    @Column(columnDefinition = "TEXT")
    private String notas;

    @Column(name = "examen_fisico", columnDefinition = "TEXT")
    private String examenFisico;

    @Column(name = "presion_sistolica")
    private Short presionSistolica;

    @Column(name = "presion_diastolica")
    private Short presionDiastolica;

    @Column(name = "frecuencia_cardiaca")
    private Short frecuenciaCardiaca;

    @Column(name = "frecuencia_respiratoria")
    private Short frecuenciaRespiratoria;

    private BigDecimal temperatura;

    @Column(name = "saturacion_o2")
    private Short saturacionO2;

    @Column(name = "peso_kg")
    private BigDecimal pesoKg;

    @Column(name = "talla_cm")
    private BigDecimal tallaCm;

    @Column(name = "glucosa_mg_dl")
    private Short glucosaMgDl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<DiagnosticoItem> diagnosticos = new ArrayList<>();

    // impresion clinica en texto libre (complementa los codigos CIE-10)
    @Column(columnDefinition = "TEXT")
    private String diagnostico;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "receta_items", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<RecetaItem> recetaItems = new ArrayList<>();

    // recetas anteriores a V19, escritas en texto libre
    @Column(columnDefinition = "TEXT")
    private String receta;

    @Column(columnDefinition = "TEXT")
    private String indicaciones;

    @Column(name = "proximo_control")
    private LocalDate proximoControl;

    // V34: pronostico (NOM-004) y firma. Firmada, la nota ya no se altera:
    // se corrige con notas aclaratorias.
    @Column(columnDefinition = "TEXT")
    private String pronostico;

    @Column(name = "firmada_en")
    private Instant firmadaEn;

    @Column(name = "firmada_por")
    private UUID firmadaPor;

    @Column(name = "codigo_verificacion", nullable = false, unique = true, updatable = false, length = 12)
    private String codigoVerificacion;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();

    @Column(name = "actualizado_en")
    private Instant actualizadoEn;
}
