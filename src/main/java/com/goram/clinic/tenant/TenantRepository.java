package com.goram.clinic.tenant;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByNit(String nit);

    boolean existsByNit(String nit);

    boolean existsByNitAndIdNot(String nit, java.util.UUID id);

    Optional<Tenant> findByCodigoReferido(String codigoReferido);

    boolean existsByCodigoReferido(String codigoReferido);

    Optional<Tenant> findByAgendaSlug(String agendaSlug);

    boolean existsByAgendaSlugAndIdNot(String agendaSlug, UUID id);
}
