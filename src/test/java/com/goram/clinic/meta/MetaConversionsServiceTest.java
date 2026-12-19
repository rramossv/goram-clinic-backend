package com.goram.clinic.meta;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// El formato que exige Meta: datos personales normalizados y con SHA-256,
// fbp/fbc/IP/navegador sin hash, y el mismo event_id del navegador.
class MetaConversionsServiceTest {

    private static final UUID CLINICA = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Test
    void hasheaCorreoTelefonoIdYPais() {
        MetaConversionsService.Clinica c = new MetaConversionsService.Clinica("  Dra.Ana@Correo.COM ", "7000-1234", "SV",
                "fb.1.1700000000.123", "fb.1.1700000000.abc", "200.1.2.3", "Mozilla/5.0", CLINICA, new BigDecimal("30.00"));
        Map<String, Object> e = MetaConversionsService.evento("StartTrial", "ev-1", "https://clinic.goramsv.com/registro", c,
                Map.of("value", new BigDecimal("30.00"), "currency", "USD"), Instant.ofEpochSecond(1_766_000_000L));

        assertThat(e.get("event_name")).isEqualTo("StartTrial");
        assertThat(e.get("event_id")).isEqualTo("ev-1");
        assertThat(e.get("event_time")).isEqualTo(1_766_000_000L);
        assertThat(e.get("action_source")).isEqualTo("website");

        @SuppressWarnings("unchecked")
        Map<String, Object> u = (Map<String, Object>) e.get("user_data");
        assertThat(u.get("em")).isEqualTo(List.of(MetaConversionsService.sha256("dra.ana@correo.com")));
        assertThat(u.get("ph")).isEqualTo(List.of(MetaConversionsService.sha256("50370001234")));
        assertThat(u.get("external_id")).isEqualTo(List.of(MetaConversionsService.sha256(CLINICA.toString())));
        assertThat(u.get("country")).isEqualTo(List.of(MetaConversionsService.sha256("sv")));
        assertThat(u.get("fbp")).isEqualTo("fb.1.1700000000.123");
        assertThat(u.get("fbc")).isEqualTo("fb.1.1700000000.abc");
        assertThat(u.get("client_ip_address")).isEqualTo("200.1.2.3");
        assertThat(u.get("client_user_agent")).isEqualTo("Mozilla/5.0");
        // nada en claro
        assertThat(u.toString()).doesNotContain("correo.com").doesNotContain("70001234").doesNotContain("7000-1234");
    }

    @Test
    void sha256HexEnMinusculas() {
        assertThat(MetaConversionsService.sha256("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void telefonoConCodigoDelPais() {
        assertThat(MetaConversionsService.telefonoInternacional("7000-1234", "SV")).isEqualTo("50370001234");
        assertThat(MetaConversionsService.telefonoInternacional("+503 7000 1234", "SV")).isEqualTo("50370001234");
        assertThat(MetaConversionsService.telefonoInternacional("5512345678", "MX")).isEqualTo("525512345678");
        assertThat(MetaConversionsService.telefonoInternacional("5123-4567", "GT")).isEqualTo("50251234567");
        assertThat(MetaConversionsService.telefonoInternacional("", "SV")).isNull();
        assertThat(MetaConversionsService.telefonoInternacional(null, "SV")).isNull();
    }

    @Test
    void sinDatosOpcionalesNoMandaCamposVacios() {
        MetaConversionsService.Clinica c = new MetaConversionsService.Clinica("a@b.com", null, "SV", null, null, null, null,
                CLINICA, new BigDecimal("30"));
        @SuppressWarnings("unchecked")
        Map<String, Object> u = (Map<String, Object>) MetaConversionsService.evento("Purchase", "tx-9", "u", c, Map.of(),
                Instant.now()).get("user_data");
        assertThat(u).containsOnlyKeys("em", "external_id", "country");
    }
}
