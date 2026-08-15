package com.goram.clinic.factura;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacturaRepository extends JpaRepository<Factura, UUID> {

    List<Factura> findAllByOrderByCreadoEnDesc();

    List<Factura> findByPacienteIdOrderByCreadoEnDesc(UUID pacienteId);
}
