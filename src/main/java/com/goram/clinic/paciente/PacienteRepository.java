package com.goram.clinic.paciente;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PacienteRepository extends JpaRepository<Paciente, UUID> {

    List<Paciente> findAllByOrderByNombreAsc();

    long countByActivoTrue();
}
