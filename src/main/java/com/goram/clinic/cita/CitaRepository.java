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

    // V31: enlace secreto del paciente
    @Query("SELECT c FROM Cita c JOIN FETCH c.paciente JOIN FETCH c.doctor JOIN FETCH c.tenant WHERE c.tokenPaciente = :token")
    java.util.Optional<Cita> findByTokenPaciente(String token);

    // Citas del dia que aun no recibieron el correo de confirmacion, solo de
    // clinicas cuyo plan incluye la agenda en linea (corre como sistema).
    @Query("SELECT c FROM Cita c JOIN FETCH c.paciente p JOIN FETCH c.doctor JOIN FETCH c.tenant t "
            + "WHERE c.estado = com.goram.clinic.cita.EstadoCita.PROGRAMADA AND c.confirmacionEnviadaEn IS NULL "
            + "AND c.fechaHora > :desde AND c.fechaHora < :hasta AND p.email IS NOT NULL AND p.email <> '' "
            + "AND EXISTS (SELECT s FROM Suscripcion s WHERE s.tenant = t AND s.plan.incluyeAgendaEnLinea = true) "
            + "ORDER BY c.fechaHora")
    List<Cita> findParaConfirmar(Instant desde, Instant hasta);

    // freno al abuso: citas en linea aun pendientes de la misma persona
    @Query(value = "SELECT count(*) FROM citas c JOIN pacientes p ON p.id = c.paciente_id "
            + "WHERE c.origen = 'EN_LINEA' AND c.estado IN ('PROGRAMADA', 'CONFIRMADA') AND c.fecha_hora > now() "
            + "AND (lower(p.email) = lower(:email) OR regexp_replace(coalesce(p.telefono, ''), '[^0-9]', '', 'g') = :digitos)",
            nativeQuery = true)
    long contarEnLineaPendientes(String email, String digitos);
}
