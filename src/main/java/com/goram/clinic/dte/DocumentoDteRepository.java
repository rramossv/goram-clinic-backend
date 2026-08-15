package com.goram.clinic.dte;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentoDteRepository extends JpaRepository<DocumentoTributarioElectronico, UUID> {

    Optional<DocumentoTributarioElectronico> findByFacturaId(UUID facturaId);
}
