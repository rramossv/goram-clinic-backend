package com.goram.clinic.farmacia;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmaciaRepository extends JpaRepository<Farmacia, UUID> {

    List<Farmacia> findAllByOrderByNombreAsc();
}
