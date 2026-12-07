package com.goram.clinic.expediente;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentimientoRepository extends JpaRepository<Consentimiento, UUID> {

    @EntityGraph(attributePaths = {"paciente", "medico"})
    List<Consentimiento> findByPacienteIdOrderByCreadoEnDesc(UUID pacienteId);
}
