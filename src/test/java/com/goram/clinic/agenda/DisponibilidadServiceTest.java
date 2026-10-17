package com.goram.clinic.agenda;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.goram.clinic.common.ConflictException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DisponibilidadServiceTest {

    private final HorarioAtencionRepository horarios = mock(HorarioAtencionRepository.class);
    private final BloqueoAgendaRepository bloqueos = mock(BloqueoAgendaRepository.class);
    private final DisponibilidadService service = new DisponibilidadService(horarios, bloqueos);
    private final UUID doctor = UUID.randomUUID();
    // lunes 2 de noviembre de 2026
    private final LocalDate lunes = LocalDate.of(2026, 11, 2);

    private Instant a(LocalDate dia, int hora, int minuto) {
        return ZonedDateTime.of(dia, LocalTime.of(hora, minuto), DisponibilidadService.ZONA).toInstant();
    }

    @BeforeEach
    void setUp() {
        when(bloqueos.cruzados(eq(doctor), any(), any())).thenReturn(List.of());
        when(horarios.findByDoctorIdOrderByDiaSemanaAscHoraInicioAsc(doctor)).thenReturn(List.of(
                HorarioAtencion.builder().diaSemana((short) 1).horaInicio(LocalTime.of(8, 0)).horaFin(LocalTime.of(12, 0)).build(),
                HorarioAtencion.builder().diaSemana((short) 1).horaInicio(LocalTime.of(14, 0)).horaFin(LocalTime.of(18, 0)).build()));
    }

    @Test
    void dentroDelHorarioSeAgenda() {
        assertThatCode(() -> service.validar(doctor, a(lunes, 9, 0), a(lunes, 9, 30), false)).doesNotThrowAnyException();
        assertThatCode(() -> service.validar(doctor, a(lunes, 17, 30), a(lunes, 18, 0), false)).doesNotThrowAnyException();
    }

    @Test
    void fueraDelHorarioPideConfirmacion() {
        assertThatThrownBy(() -> service.validar(doctor, a(lunes, 12, 30), a(lunes, 13, 0), false))
                .isInstanceOf(FueraDeHorarioException.class)
                .hasMessageContaining("8:00");
        assertThatThrownBy(() -> service.validar(doctor, a(lunes.plusDays(1), 9, 0), a(lunes.plusDays(1), 9, 30), false))
                .isInstanceOf(FueraDeHorarioException.class)
                .hasMessageContaining("ese día no está");
        assertThatCode(() -> service.validar(doctor, a(lunes, 12, 30), a(lunes, 13, 0), true)).doesNotThrowAnyException();
    }

    @Test
    void unBloqueoImpideAgendarAunqueSeConfirme() {
        when(bloqueos.cruzados(eq(doctor), any(), any())).thenReturn(List.of(
                BloqueoAgenda.builder().desde(a(lunes, 0, 0)).hasta(a(lunes, 0, 0).plus(3, ChronoUnit.DAYS)).motivo("Congreso").build()));
        assertThatThrownBy(() -> service.validar(doctor, a(lunes, 9, 0), a(lunes, 9, 30), true))
                .isInstanceOf(ConflictException.class)
                .isNotInstanceOf(FueraDeHorarioException.class)
                .hasMessageContaining("Congreso");
    }

    @Test
    void sinHorarioConfiguradoSeAgendaCuandoSea() {
        UUID otro = UUID.randomUUID();
        when(bloqueos.cruzados(eq(otro), any(), any())).thenReturn(List.of());
        when(horarios.findByDoctorIdOrderByDiaSemanaAscHoraInicioAsc(otro)).thenReturn(List.of());
        assertThatCode(() -> service.validar(otro, a(lunes, 22, 0), a(lunes, 22, 30), false)).doesNotThrowAnyException();
    }
}
