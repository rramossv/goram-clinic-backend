package com.goram.clinic.cita;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CitaRepository extends JpaRepository<Cita, UUID> {

    List<Cita> findAllByOrderByFechaHoraAsc();

    List<Cita> findByDoctorIdOrderByFechaHoraAsc(UUID doctorId);

    // usado para detectar traslapes: candidatas dentro de una ventana alrededor
    // del horario solicitado, excluyendo canceladas
    List<Cita> findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(
            UUID doctorId, EstadoCita estadoExcluido, Instant desde, Instant hasta);
}
