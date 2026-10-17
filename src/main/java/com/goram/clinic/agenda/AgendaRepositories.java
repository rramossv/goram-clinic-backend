package com.goram.clinic.agenda;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

final class AgendaRepositories {

    private AgendaRepositories() {
    }
}

interface HorarioAtencionRepository extends JpaRepository<HorarioAtencion, UUID> {

    List<HorarioAtencion> findByDoctorIdOrderByDiaSemanaAscHoraInicioAsc(UUID doctorId);

    List<HorarioAtencion> findAllByOrderByDiaSemanaAscHoraInicioAsc();

    @Modifying
    @Query("delete from HorarioAtencion h where h.doctor.id = :doctorId")
    void borrarDelDoctor(UUID doctorId);
}

interface BloqueoAgendaRepository extends JpaRepository<BloqueoAgenda, UUID> {

    // bloqueos que se cruzan con [desde, hasta)
    @Query("select b from BloqueoAgenda b where b.doctor.id = :doctorId and b.desde < :hasta and b.hasta > :desde")
    List<BloqueoAgenda> cruzados(UUID doctorId, Instant desde, Instant hasta);

    @Query("select b from BloqueoAgenda b where b.hasta > :desde order by b.desde")
    List<BloqueoAgenda> vigentesDesde(Instant desde);
}
