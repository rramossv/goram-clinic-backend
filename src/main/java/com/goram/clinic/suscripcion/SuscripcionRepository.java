package com.goram.clinic.suscripcion;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SuscripcionRepository extends JpaRepository<Suscripcion, UUID> {

    Optional<Suscripcion> findByTenantId(UUID tenantId);

    // usadas por el job de cobro/suspension automatica (corre en contexto
    // "super admin" bypass, ve todos los tenants)
    List<Suscripcion> findByEstadoAndProximaFechaCobroLessThanEqual(EstadoSuscripcion estado, Instant fecha);
}
