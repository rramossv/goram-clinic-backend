package com.goram.clinic.consulta.escriba;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.goram.clinic.cita.CitaRepository;
import com.goram.clinic.paciente.Paciente;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EscribaClinicoServiceTest {

    @Test
    void sinClaveQuedaDesactivadoYLoDiceConClaridad() {
        EscribaClinicoService s = new EscribaClinicoService(mock(CitaRepository.class), "", "claude-opus-5-5");

        assertThat(s.disponible()).isFalse();
        assertThatThrownBy(() -> s.ordenar(UUID.randomUUID(), "Paciente con cefalea"))
                .isInstanceOf(EscribaClinicoService.IaNoDisponibleException.class)
                .hasMessageContaining("no está activado");
    }

    @Test
    void alModeloSoloViajanEdadYSexoNuncaLaIdentidad() {
        Paciente p = Paciente.builder().nombre("Gabriela Morales Fuentes").documentoIdentidad("04587219-3")
                .fechaNacimiento(LocalDate.now().minusYears(39).minusDays(3)).sexo("F").build();

        String contexto = EscribaClinicoService.contexto(p);

        assertThat(contexto).isEqualTo("Datos del paciente: 39 anos, sexo femenino.");
        assertThat(contexto).doesNotContain("Gabriela").doesNotContain("04587219");
    }

    @Test
    void elEsquemaDeLaNotaEsValidoParaSalidaEstructurada() {
        // la libreria valida el esquema derivado del record al construir la peticion
        var params = com.anthropic.models.messages.MessageCreateParams.builder()
                .model("claude-opus-5-5")
                .maxTokens(1000L)
                .outputConfig(NotaClinicaIa.class)
                .addUserMessage("prueba")
                .build();
        assertThat(params.rawParams().outputConfig()).isPresent();
    }

    @Test
    void lasInstruccionesProhibenInventarYPidenAdvertencias() {
        assertThat(EscribaClinicoService.INSTRUCCIONES).contains("No invente").contains("advertencias").contains("MEDICO");
    }
}
