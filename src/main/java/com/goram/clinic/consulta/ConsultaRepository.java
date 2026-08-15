package com.goram.clinic.consulta;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultaRepository extends JpaRepository<Consulta, UUID> {

    Optional<Consulta> findByCitaId(UUID citaId);

    boolean existsByCitaId(UUID citaId);
}
