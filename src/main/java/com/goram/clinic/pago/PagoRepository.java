package com.goram.clinic.pago;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PagoRepository extends JpaRepository<Pago, UUID> {

    List<Pago> findBySuscripcionIdOrderByCreadoEnDesc(UUID suscripcionId);

    boolean existsBySuscripcionIdAndEstado(UUID suscripcionId, EstadoPago estado);

    Optional<Pago> findFirstBySuscripcionIdAndEstadoOrderByCreadoEnDesc(UUID suscripcionId, EstadoPago estado);

    boolean existsByMetodoAndEstadoAndReferenciaPasarela(String metodo, EstadoPago estado, String referenciaPasarela);

    // el webhook y el regreso del cliente pueden llegar a la vez: uno espera al otro
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pago p where p.id = :id")
    Optional<Pago> bloquear(@Param("id") UUID id);
}
