package com.goram.clinic.usuario;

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
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // null solo para SUPER_ADMIN (usuario del dueño del SaaS, sin clinica asociada)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private Tenant tenant;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Rol rol;

    @Column(nullable = false)
    @Builder.Default
    private boolean activo = true;

    // Ver migracion V14: true para todo DOCTOR, y para un ADMIN_CLINICA que
    // tambien es medico (p. ej. el doctor de un consultorio individual).
    @Column(name = "atiende_pacientes", nullable = false)
    @Builder.Default
    private boolean atiendePacientes = false;

    // Membrete profesional (V19): especialidad, numero de la Junta de
    // Vigilancia de la Profesion Medica y firma escaneada.
    @Column(length = 120)
    private String especialidad;

    @Column(length = 20)
    private String jvpm;

    // V34: Mexico pide en la receta la institucion que expidio el titulo
    @Column(name = "institucion_titulo")
    private String institucionTitulo;

    @Column(name = "cedula_especialidad")
    private String cedulaEspecialidad;

    @Column(name = "firma_imagen", columnDefinition = "TEXT")
    private String firmaImagen;

    // V27: foto del sello del medico, junto a la firma en sus documentos
    @Column(name = "sello_imagen", columnDefinition = "TEXT")
    private String selloImagen;

    // Avisos push (V21): minutos antes de cada cita (0 = sin aviso), llegada a
    // sala de espera y resumen de la manana.
    @Column(name = "aviso_cita_minutos", nullable = false)
    @Builder.Default
    private short avisoCitaMinutos = 15;

    @Column(name = "aviso_llegada", nullable = false)
    @Builder.Default
    private boolean avisoLlegada = true;

    @Column(name = "resumen_diario", nullable = false)
    @Builder.Default
    private boolean resumenDiario = true;

    @Column(name = "password_reset_token")
    private String passwordResetToken;

    @Column(name = "password_reset_expira_en")
    private Instant passwordResetExpiraEn;

    @Column(name = "creado_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadoEn = Instant.now();
}
