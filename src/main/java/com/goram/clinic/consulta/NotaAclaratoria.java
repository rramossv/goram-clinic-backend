package com.goram.clinic.consulta;

import com.goram.clinic.tenant.Tenant;
import com.goram.clinic.usuario.Usuario;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

/** Correccion de una nota ya firmada: la original queda intacta (NOM-004). */
@Entity
@Table(name = "notas_aclaratorias")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotaAclaratoria {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @Column(name = "consulta_id", nullable = false, updatable = false)
    private UUID consultaId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autor_id", nullable = false, updatable = false)
    private Usuario autor;

    @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
    private String texto;

    @Column(name = "creada_en", nullable = false, updatable = false)
    @Builder.Default
    private Instant creadaEn = Instant.now();
}
