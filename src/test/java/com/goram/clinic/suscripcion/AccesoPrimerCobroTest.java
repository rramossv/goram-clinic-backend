package com.goram.clinic.suscripcion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import com.goram.clinic.pago.PagoRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class AccesoPrimerCobroTest {
    @Test
    void soloDaAccesoTemporalConAfiliacionConfirmada() {
        var acceso = new AccesoSuscripcion(mock(SuscripcionRepository.class), mock(PagoRepository.class));
        var suscripcion = Suscripcion.builder().estado(EstadoSuscripcion.PENDIENTE_PAGO).recurrenteId("test").build();
        assertTrue(acceso.requierePago(suscripcion));
        suscripcion.setRecurrenteAfiliadoEn(Instant.now());
        assertFalse(acceso.requierePago(suscripcion));
        suscripcion.setRecurrenteAfiliadoEn(Instant.now().minus(25, ChronoUnit.HOURS));
        assertTrue(acceso.requierePago(suscripcion));
        suscripcion.setRecurrenteAfiliadoEn(Instant.now());
        suscripcion.setEstado(EstadoSuscripcion.CANCELADA);
        assertTrue(acceso.requierePago(suscripcion));
    }
}
