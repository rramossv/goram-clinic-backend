package com.goram.clinic.notificacion.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goram.clinic.cita.Cita;
import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.cita.EstadoCita;
import com.goram.clinic.paciente.Paciente;
import com.goram.clinic.usuario.Rol;
import com.goram.clinic.usuario.Usuario;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AvisosPushServiceTest {

    private final CitaRepository citas = mock(CitaRepository.class);
    private final PushService push = mock(PushService.class);
    private final AvisosPushService service = new AvisosPushService(citas, push);
    private final Instant ahora = Instant.parse("2026-10-26T15:00:00Z");

    private Usuario doctor(int minutos) {
        return Usuario.builder().id(UUID.randomUUID()).nombre("Dra. Demo").email("d@x.com").passwordHash("h")
                .rol(Rol.DOCTOR).avisoCitaMinutos((short) minutos).build();
    }

    private Cita cita(Usuario doctor, int enMinutos) {
        return Cita.builder().id(UUID.randomUUID()).doctor(doctor).paciente(Paciente.builder().nombre("Ana Martínez").build())
                .fechaHora(ahora.plus(enMinutos, ChronoUnit.MINUTES)).estado(EstadoCita.CONFIRMADA).motivo("Control").build();
    }

    @Test
    void avisaSoloCuandoFaltaLoQueElMedicoEligio() {
        Usuario dra = doctor(15);
        Cita pronto = cita(dra, 14);
        Cita luego = cita(dra, 40);
        when(citas.findProximasSinAvisoPush(any(), any(), any())).thenReturn(List.of(pronto, luego));

        int n = service.avisarProximasCitas(ahora);

        assertThat(n).isEqualTo(1);
        ArgumentCaptor<PushService.Mensaje> mensaje = ArgumentCaptor.forClass(PushService.Mensaje.class);
        verify(push).enviarAUsuario(eq(dra.getId()), mensaje.capture());
        assertThat(mensaje.getValue().titulo()).isEqualTo("En 14 min: Ana Martínez");
        assertThat(mensaje.getValue().url()).isEqualTo("/atencion/" + pronto.getId());
        assertThat(pronto.getAvisoPushEnviadoEn()).isEqualTo(ahora);
        assertThat(luego.getAvisoPushEnviadoEn()).isNull();
    }

    @Test
    void conCeroMinutosNoSeAvisa() {
        when(citas.findProximasSinAvisoPush(any(), any(), any())).thenReturn(List.of(cita(doctor(0), 5)));
        assertThat(service.avisarProximasCitas(ahora)).isZero();
        verify(push, never()).enviarAUsuario(any(), any());
    }

    @Test
    void laLlegadaNoSeAvisaAlMismoMedicoQueLaMarco() {
        Usuario dra = doctor(15);
        Cita c = cita(dra, 5);
        when(citas.findById(c.getId())).thenReturn(Optional.of(c));

        service.avisarLlegada(c.getId(), dra.getId());
        verify(push, never()).enviarAUsuario(any(), any());

        service.avisarLlegada(c.getId(), UUID.randomUUID());
        verify(push).enviarAUsuario(eq(dra.getId()), any());
    }
}
