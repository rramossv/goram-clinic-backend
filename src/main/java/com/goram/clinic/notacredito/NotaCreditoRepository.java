package com.goram.clinic.notacredito;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaCreditoRepository extends JpaRepository<NotaCredito, UUID> {

    List<NotaCredito> findByFacturaIdOrderByCreadoEnDesc(UUID facturaId);
}
