package com.goram.clinic.pago;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoRepository extends JpaRepository<Pago, UUID> {

    List<Pago> findBySuscripcionIdOrderByCreadoEnDesc(UUID suscripcionId);

    boolean existsBySuscripcionIdAndEstado(UUID suscripcionId, EstadoPago estado);
}
