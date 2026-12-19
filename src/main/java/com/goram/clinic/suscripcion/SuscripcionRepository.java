package com.goram.clinic.suscripcion;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SuscripcionRepository extends JpaRepository<Suscripcion, UUID> {

    Optional<Suscripcion> findByTenantId(UUID tenantId);

    // usadas por el job de cobro/suspension automatica (corre en contexto
    // "super admin" bypass, ve todos los tenants)
    List<Suscripcion> findByEstadoAndProximaFechaCobroLessThanEqual(EstadoSuscripcion estado, Instant fecha);

    Optional<Suscripcion> findByRecurrenteId(String recurrenteId);

    List<Suscripcion> findByEstadoAndPruebaHastaAfter(EstadoSuscripcion estado, Instant fecha);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Suscripcion s where s.id = :id")
    Optional<Suscripcion> bloquear(@Param("id") UUID id);
}
