package com.goram.clinic.consulta;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaAclaratoriaRepository extends JpaRepository<NotaAclaratoria, UUID> {

    @EntityGraph(attributePaths = "autor")
    List<NotaAclaratoria> findByConsultaIdOrderByCreadaEnAsc(UUID consultaId);
}
