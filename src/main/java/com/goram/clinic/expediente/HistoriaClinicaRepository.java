package com.goram.clinic.expediente;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistoriaClinicaRepository extends JpaRepository<HistoriaClinica, UUID> {
    Optional<HistoriaClinica> findByPacienteId(UUID pacienteId);
}
