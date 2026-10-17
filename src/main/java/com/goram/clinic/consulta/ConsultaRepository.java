package com.goram.clinic.consulta;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ConsultaRepository extends JpaRepository<Consulta, UUID> {

    Optional<Consulta> findByCitaId(UUID citaId);

    boolean existsByCitaId(UUID citaId);

    @EntityGraph(attributePaths = {"cita", "cita.paciente", "cita.doctor"})
    List<Consulta> findAllByOrderByCitaFechaHoraDesc();

    @EntityGraph(attributePaths = {"cita", "cita.paciente", "cita.doctor"})
    List<Consulta> findByCitaPacienteIdOrderByCitaFechaHoraDesc(UUID pacienteId);

    @EntityGraph(attributePaths = {"cita", "cita.paciente", "cita.doctor", "tenant"})
    Optional<Consulta> findByCodigoVerificacion(String codigoVerificacion);

    interface MedicamentoFrecuente {
        String getMedicamento();
        String getDosis();
        String getFrecuencia();
        String getDuracion();
        String getIndicaciones();
    }

    // RLS limita la consulta a la clinica actual. Por cada medicamento
    // (sin distinguir mayusculas) se toma la indicacion mas reciente.
    @Query(value = """
            SELECT medicamento, dosis, frecuencia, duracion, indicaciones FROM (
                SELECT DISTINCT ON (lower(item->>'medicamento'))
                       item->>'medicamento' AS medicamento,
                       item->>'dosis' AS dosis,
                       item->>'frecuencia' AS frecuencia,
                       item->>'duracion' AS duracion,
                       item->>'indicaciones' AS indicaciones,
                       count(*) OVER (PARTITION BY lower(item->>'medicamento')) AS usos
                  FROM consultas c, jsonb_array_elements(c.receta_items) AS item
                 ORDER BY lower(item->>'medicamento'), c.creado_en DESC
            ) t
            ORDER BY usos DESC, medicamento
            LIMIT 200
            """, nativeQuery = true)
    List<MedicamentoFrecuente> medicamentosFrecuentes();
}
