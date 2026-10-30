package com.goram.clinic.asistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.goram.clinic.asistente.AsistenteService.Respuesta;
import com.goram.clinic.asistente.AsistenteService.Turno;
import com.goram.clinic.plan.Plan;
import com.goram.clinic.plan.PlanRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

// Sin clave de Anthropic: la guia local responde con hechos del producto.
class AsistenteServiceTest {

    private final PlanRepository planes = mock(PlanRepository.class);
    private final AsistenteService service = new AsistenteService(planes, "", "claude-opus-5-5");

    {
        when(planes.findByActivoTrueOrderByPrecioMensualAsc()).thenReturn(List.of(
                Plan.builder().codigo("CONSULTORIO").nombre("Consultorio").precioMensual(new BigDecimal("30.00")).limiteDoctores(1).limiteUsuarios(2).build(),
                Plan.builder().codigo("CONSULTORIO_PRO").nombre("Consultorio Pro").precioMensual(new BigDecimal("40.00")).limiteDoctores(1).limiteUsuarios(2).incluyeFacturacionElectronica(true).build(),
                Plan.builder().codigo("CLINICA").nombre("Clínica").precioMensual(new BigDecimal("50.00")).limiteDoctores(5).limiteUsuarios(10).incluyeFacturacionElectronica(true).build()));
    }

    private Respuesta preguntar(String... textos) {
        List<Turno> historial = new ArrayList<>();
        for (int i = 0; i < textos.length; i++) {
            historial.add(new Turno(i % 2 == 0 ? "usuario" : "asistente", textos[i]));
        }
        return service.responder(historial);
    }

    @Test
    void losPreciosSalenDeLaBaseDeDatos() {
        Respuesta r = preguntar("¿Cuánto cuesta?");
        assertThat(r.respuesta()).contains("Consultorio: $30 al mes").contains("Clínica: $50").contains("hasta 5 médicos");
        assertThat(r.pantalla()).isEqualTo("planes");
        assertThat(r.origen()).isEqualTo("guia");
    }

    @Test
    void recomiendaPlanSegunLaPractica() {
        assertThat(preguntar("¿Cuál plan me conviene?").respuesta())
                .contains("Consultorio ($30 al mes)").contains("Consultorio Pro ($40)").contains("Clínica ($50)");
    }

    @Test
    void clasificaPreguntasSinTildesNiSignos() {
        assertThat(preguntar("como hago una receta").pantalla()).isEqualTo("receta");
        assertThat(preguntar("Sirve en el CELULAR??").pantalla()).isEqualTo("movil");
        assertThat(preguntar("mis datos estan seguros").pantalla()).isEqualTo("seguridad");
        assertThat(preguntar("emiten DTE de hacienda?").respuesta()).contains("facturas internas").doesNotContain("etapa final");
    }

    @Test
    void explicaDondeTocarDentroDelSistema() {
        assertThat(preguntar("donde pongo mi firma").respuesta()).contains("Mi perfil").contains("Membrete profesional");
        assertThat(preguntar("como registro un paciente nuevo").respuesta()).contains("Nuevo paciente");
        assertThat(preguntar("algo no funciona, quiero hablar con alguien").respuesta()).contains(ConocimientoAsistente.CONTACTO);
    }

    @Test
    void laGuiaAvanzaPasoAPaso() {
        Respuesta paso1 = preguntar("Enséñeme a usarlo");
        assertThat(paso1.respuesta()).startsWith("Paso 1 de 5");
        Respuesta paso2 = preguntar("Enséñeme a usarlo", paso1.respuesta(), "Siguiente paso");
        assertThat(paso2.respuesta()).startsWith("Paso 2 de 5");
        assertThat(paso2.pantalla()).isEqualTo("agenda");
        Respuesta paso5 = preguntar("x", "Paso 4 de 5 · Receta", "Siguiente paso");
        assertThat(paso5.respuesta()).startsWith("Paso 5 de 5");
    }

    @Test
    void loQueNoSabeLoDiceSinInventar() {
        Respuesta r = preguntar("¿se integra con el seguro social del ISSS?");
        assertThat(r.respuesta()).contains("no la tengo preparada").contains(ConocimientoAsistente.CONTACTO);
        assertThat(r.sugerencias()).isNotEmpty();
    }

    @Test
    void elPromptDeClaudeLlevaPreciosRealesYProhibeInventar() {
        String prompt = ConocimientoAsistente.promptSistema(planes.findByActivoTrueOrderByPrecioMensualAsc());
        assertThat(prompt).contains("Consultorio Pro: $40 al mes").contains("no lo invente").contains("Nunca diga que ya transmite a Hacienda")
                .contains(ConocimientoAsistente.CONTACTO).doesNotContain("CORREO_SOPORTE");
    }
}
