package com.goram.clinic.cita;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CitaRepository extends JpaRepository<Cita, UUID> {

    List<Cita> findAllByOrderByFechaHoraAsc();

    @Query("SELECT c FROM Cita c JOIN FETCH c.doctor JOIN FETCH c.paciente WHERE c.avisoPushEnviadoEn IS NULL "
            + "AND c.estado IN :estados AND c.fechaHora BETWEEN :desde AND :hasta ORDER BY c.fechaHora")
    List<Cita> findProximasSinAvisoPush(java.util.Collection<EstadoCita> estados, Instant desde, Instant hasta);

    @Query("SELECT c FROM Cita c JOIN FETCH c.doctor JOIN FETCH c.paciente WHERE c.estado IN :estados "
            + "AND c.fechaHora >= :desde AND c.fechaHora < :hasta ORDER BY c.fechaHora")
    List<Cita> findDelDia(java.util.Collection<EstadoCita> estados, Instant desde, Instant hasta);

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
