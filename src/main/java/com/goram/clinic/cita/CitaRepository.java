package com.goram.clinic.cita;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CitaRepository extends JpaRepository<Cita, UUID> {

    List<Cita> findAllByOrderByFechaHoraAsc();

    List<Cita> findByDoctorIdOrderByFechaHoraAsc(UUID doctorId);

    // usado para detectar traslapes: candidatas dentro de una ventana alrededor
    // del horario solicitado, excluyendo canceladas
    List<Cita> findByDoctorIdAndEstadoNotAndFechaHoraBetweenOrderByFechaHoraAsc(
            UUID doctorId, EstadoCita estadoExcluido, Instant desde, Instant hasta);

    // usado por el job de recordatorios (corre cruzando todos los tenants,
    // como SuscripcionRenovacionJob): citas futuras, todavia no recordadas,
    // que entran en la ventana de aviso y no fueron canceladas.
    @Query("SELECT c FROM Cita c WHERE c.recordatorioEnviadoEn IS NULL "
            + "AND c.estado IN ('PROGRAMADA', 'CONFIRMADA') "
            + "AND c.fechaHora BETWEEN :ahora AND :limite")
    List<Cita> findPendientesDeRecordatorio(Instant ahora, Instant limite);
}
