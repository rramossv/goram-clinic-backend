package com.goram.clinic.consulta;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlantillaConsultaRepository extends JpaRepository<PlantillaConsulta, UUID> {

    List<PlantillaConsulta> findAllByOrderByNombreAsc();
}
