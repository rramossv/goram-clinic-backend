package com.goram.clinic.plan;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    Optional<Plan> findByCodigo(String codigo);

    List<Plan> findByActivoTrueOrderByPrecioMensualAsc();
}
