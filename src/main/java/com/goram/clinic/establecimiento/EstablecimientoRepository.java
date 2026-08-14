package com.goram.clinic.establecimiento;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EstablecimientoRepository extends JpaRepository<Establecimiento, UUID> {

    List<Establecimiento> findByTenantId(UUID tenantId);
}
